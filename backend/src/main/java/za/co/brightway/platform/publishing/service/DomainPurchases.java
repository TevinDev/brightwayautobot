package za.co.brightway.platform.publishing.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import za.co.brightway.platform.publishing.domain.Domain;
import za.co.brightway.platform.publishing.domain.DomainRenewal;
import za.co.brightway.platform.publishing.domain.DomainTransaction;
import za.co.brightway.platform.publishing.edge.EdgeDomainPort;
import za.co.brightway.platform.publishing.registrar.RegistrarPort;
import za.co.brightway.platform.publishing.repo.DomainRenewalRepository;
import za.co.brightway.platform.publishing.repo.DomainRepository;
import za.co.brightway.platform.publishing.repo.DomainTransactionRepository;
import za.co.brightway.platform.shared.payment.PaymentSettled;

/**
 * Finishes a domain purchase after the customer has paid.
 *
 * <ol>
 *   <li>The payment result arrives as a {@link PaymentSettled} event. Inside the same transaction the domain
 *       moves to REGISTERING (paid) or, if the payment failed, is released.</li>
 *   <li>Once that is committed, the registrar is called. If it fails, the domain stays REGISTERING and is
 *       retried every few minutes. The customer has paid, so it is never dropped.</li>
 * </ol>
 */
@Service
public class DomainPurchases {

    static final int MAX_ATTEMPTS = 10;
    static final Duration RETRY_AFTER = Duration.ofMinutes(5);
    static final Duration HOLD_UNPAID_FOR = Duration.ofHours(24);
    /** A bank transfer can take up to three working days to show, plus a weekend. */
    static final Duration HOLD_UNPAID_EFT_FOR = Duration.ofDays(7);
    private static final Logger log = LoggerFactory.getLogger(DomainPurchases.class);

    private final DomainRepository domains;
    private final DomainTransactionRepository transactions;
    private final DomainRenewalRepository renewals;
    private final RegistrarPort registrar;
    private final EdgeDomainPort edge;
    private final TransactionTemplate tx;
    private final PurchasePayments purchasePayments;

    public DomainPurchases(DomainRepository domains, DomainTransactionRepository transactions,
                           DomainRenewalRepository renewals, RegistrarPort registrar,
                           EdgeDomainPort edge, PlatformTransactionManager txManager,
                           PurchasePayments purchasePayments) {
        this.purchasePayments = purchasePayments;
        this.domains = domains;
        this.transactions = transactions;
        this.renewals = renewals;
        this.registrar = registrar;
        this.edge = edge;
        // Always a fresh transaction: after-commit callbacks still see the payment's finished transaction.
        this.tx = new TransactionTemplate(txManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Runs inside the payment's own transaction, so "paid" and "domain marked paid" succeed or fail together. */
    @EventListener
    public void onPaymentSettled(PaymentSettled event) {
        if (!PaymentSettled.DOMAIN.equals(event.purpose()) || event.domainId() == null) {
            return;
        }
        Domain d = domains.findById(event.domainId()).orElse(null);
        if (d == null) {
            log.error("Payment {} was for a domain that no longer exists: {}", event.paymentId(), event.domainId());
            return;
        }
        if (!event.paid()) {
            if (Domain.AWAITING_PAYMENT.equals(d.getStatus())) {
                d.release("The payment did not go through.");
                domains.save(d);
                record(d, "FAILED", map("reason", event.reason()));
            }
            return;
        }
        if (Domain.AWAITING_PAYMENT.equals(d.getStatus())) {
            d.markPaid();
        } else if (Domain.REMOVED.equals(d.getStatus())) {
            // Paid after the reservation was released. Take the name back if nobody else has it.
            if (domains.findByDomainAndStatusNot(d.getDomain(), Domain.REMOVED).isPresent()) {
                log.error("PAID DOMAIN CANNOT BE REGISTERED: {} was paid for (payment {}) but is now held by "
                        + "someone else. Refund the customer.", d.getDomain(), event.paymentId());
                return;
            }
            d.markPaid();
        } else {
            return; // already handled
        }
        domains.save(d);
        record(d, "PAID", map("paymentId", event.paymentId().toString()));
    }

    /** Runs only after the payment is safely saved. The registrar call is slow and can fail. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void registerAfterPayment(PaymentSettled event) {
        if (event.paid() && PaymentSettled.DOMAIN.equals(event.purpose()) && event.domainId() != null) {
            attemptRegistration(event.domainId());
        }
    }

    /** Retries registrations that failed after payment, and lets go of reservations nobody paid for. */
    @Scheduled(initialDelay = 60_000, fixedDelay = 300_000)
    public void retryAndTidy() {
        Instant now = Instant.now();
        List<UUID> due = domains.findRegistrationsToRetry(now.minus(RETRY_AFTER), MAX_ATTEMPTS);
        for (UUID id : due) {
            attemptRegistration(id);
        }
        boolean eft = purchasePayments.paysByBankTransfer();
        List<Domain> stale = domains.findStaleAwaitingPayment(now.minus(eft ? HOLD_UNPAID_EFT_FOR : HOLD_UNPAID_FOR));
        for (Domain d : stale) {
            try {
                tx.executeWithoutResult(s -> domains.findById(d.getId())
                        .filter(x -> Domain.AWAITING_PAYMENT.equals(x.getStatus()))
                        .ifPresent(x -> {
                            x.release(eft ? "Your bank transfer did not reach us within 7 days." : "Not paid for within 24 hours.");
                            domains.save(x);
                        }));
            } catch (RuntimeException e) {
                log.error("Could not release unpaid domain {}", d.getDomain(), e);
            }
        }
    }

    void attemptRegistration(UUID domainId) {
        Instant now = Instant.now();
        Boolean claimed = tx.execute(s -> domains.claimForRegistration(domainId, now, now.minus(RETRY_AFTER)) == 1);
        if (!Boolean.TRUE.equals(claimed)) {
            return;
        }
        Domain d = domains.findById(domainId).orElseThrow();
        RegistrarPort.Registration registration;
        try {
            registration = registrar.register(new RegistrarPort.RegistrationRequest(d.getDomain(),
                    new RegistrarPort.Contact(d.getRegistrantName(), d.getRegistrantEmail(), d.getRegistrantPhone(),
                            d.getRegistrantAddress(), d.getRegistrantCity(), d.getRegistrantProvince(),
                            d.getRegistrantPostalCode(), d.getRegistrantCountry() == null ? "ZA" : d.getRegistrantCountry()),
                    1));
        } catch (RuntimeException e) {
            boolean giveUp = d.getRegisterAttempts() >= MAX_ATTEMPTS;
            if (giveUp) {
                log.error("PAID DOMAIN NOT REGISTERED after {} attempts: {} (domain id {}). Needs staff.",
                        d.getRegisterAttempts(), d.getDomain(), domainId, e);
            } else {
                log.warn("Registrar {} failed for {} (attempt {}). Will retry.", registrar.providerName(),
                        d.getDomain(), d.getRegisterAttempts(), e);
            }
            tx.executeWithoutResult(s -> domains.findById(domainId).ifPresent(x -> {
                x.recordRegistrationFailure(giveUp
                        ? "We could not set up your domain yet. Our team has been told and will sort it out."
                        : "We are still setting up your domain. This can take a few minutes.");
                domains.save(x);
                record(x, "FAILED", map("attempt", x.getRegisterAttempts(), "error", String.valueOf(e.getMessage())));
            }));
            return;
        }
        RegistrarPort.Registration done = registration;
        tx.executeWithoutResult(s -> {
            Domain x = domains.findById(domainId).orElseThrow();
            x.markRegistered(done.reference(), done.expiresAt());
            domains.save(x);
            renewals.save(new DomainRenewal(x.getId(), Instant.now(), done.expiresAt(),
                    x.getPriceCents() == null ? 0 : x.getPriceCents()));
            record(x, "OK", map("registrar", registrar.providerName(), "testMode", registrar.isTestMode()));
        });
        if (d.getWebsiteId() != null) {
            attachToEdge(d.getDomain(), domainId); // a domain with no website has nothing to show yet
        }
    }

    /**
     * Tells the edge to answer for the newly registered domain. The domain is already registered and paid for, so a
     * failure here is logged for staff and never undoes it. (Pointing the domain's DNS at the edge is a separate step.)
     */
    private void attachToEdge(String domain, UUID domainId) {
        if (edge.isNoop()) {
            return;
        }
        try {
            edge.attach(domain);
        } catch (RuntimeException e) {
            log.error("Registered {} but could not add it to the edge ({}): {}", domain, edge.providerName(), e.getMessage());
            domains.findById(domainId).ifPresent(x -> transactions.save(new DomainTransaction(x.getId(),
                    x.getBusinessId(), "PURCHASE", edge.providerName(), "EDGE_FAILED",
                    map("error", String.valueOf(e.getMessage())))));
        }
    }

    private void record(Domain d, String status, Map<String, Object> detail) {
        transactions.save(new DomainTransaction(d.getId(), d.getBusinessId(), "PURCHASE", registrar.providerName(),
                status, detail));
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }
}
