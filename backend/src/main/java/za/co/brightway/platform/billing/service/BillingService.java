package za.co.brightway.platform.billing.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import za.co.brightway.platform.billing.domain.Payment;
import za.co.brightway.platform.billing.domain.Plan;
import za.co.brightway.platform.billing.domain.Subscription;
import za.co.brightway.platform.billing.gateway.PaymentGatewayPort;
import za.co.brightway.platform.billing.repo.PaymentRepository;
import za.co.brightway.platform.billing.repo.PlanPriceRepository;
import za.co.brightway.platform.billing.repo.PlanRepository;
import za.co.brightway.platform.billing.repo.SubscriptionRepository;
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.shared.flags.FeatureFlags;
import za.co.brightway.platform.shared.payment.PaymentSettled;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.site.service.SiteService;
import za.co.brightway.platform.tenancy.service.TenantAccess;

/**
 * Free trial and paid plans.
 *
 * <ul>
 *   <li>An account can start one free trial of any plan, on one of its websites. No payment details are
 *       taken. Every other website needs its own paid plan to go online.</li>
 *   <li>A trial that ends without payment pauses the website at once. Nothing is deleted.</li>
 *   <li>A paid month that is not renewed gets a short grace period, then the website is paused.</li>
 *   <li>Paying brings a paused website back.</li>
 * </ul>
 */
@Service
public class BillingService {

    /** Reason stored on a website that was paused because its plan ended. */
    public static final String PLAN_ENDED = "PLAN_ENDED";
    static final Duration GRACE = Duration.ofDays(7);
    private static final Duration CHECKOUT_REUSE = Duration.ofHours(1);
    private static final Logger log = LoggerFactory.getLogger(BillingService.class);

    private final TenantAccess tenantAccess;
    private final PlanRepository plans;
    private final PlanPriceRepository prices;
    private final SubscriptionRepository subscriptions;
    private final PaymentRepository payments;
    private final PaymentGatewayPort gateway;
    private final SiteService site;
    private final FeatureFlags flags;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final CustomerReferences references;
    private final int trialDays;

    public BillingService(TenantAccess tenantAccess, PlanRepository plans, PlanPriceRepository prices,
                          SubscriptionRepository subscriptions, PaymentRepository payments,
                          PaymentGatewayPort gateway, SiteService site, FeatureFlags flags,
                          PlatformTransactionManager txManager, AppProperties props,
                          ApplicationEventPublisher events, CustomerReferences references) {
        this.tenantAccess = tenantAccess;
        this.plans = plans;
        this.prices = prices;
        this.subscriptions = subscriptions;
        this.payments = payments;
        this.gateway = gateway;
        this.site = site;
        this.flags = flags;
        this.tx = new TransactionTemplate(txManager);
        this.events = events;
        this.references = references;
        this.trialDays = props.billing().trialDays();
    }

    // ---- reading ----

    /** Public price list. */
    @Transactional(readOnly = true)
    public Map<String, Object> catalogue() {
        Instant now = Instant.now();
        List<Map<String, Object>> items = new ArrayList<>();
        for (Plan p : plans.findByActiveTrueOrderBySortOrderAsc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", p.getCode());
            m.put("name", p.getName());
            m.put("description", p.getDescription());
            m.put("highlights", p.getHighlights());
            m.put("priceCents", currentPrice(p, now));
            m.put("available", sellable(p));
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("trialDays", trialDays);
        out.put("testMode", gateway.isTestMode());
        out.put("manualPayments", gateway.isManual());
        out.put("plans", items);
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> status(UUID businessId) {
        Business business = tenantAccess.requireBusiness(businessId, false);
        Instant now = Instant.now();
        Optional<Subscription> live = subscriptions.findLive(businessId).filter(s -> s.isLiveAt(now));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("trialDays", trialDays);
        m.put("testMode", gateway.isTestMode());
        if (live.isPresent()) {
            Subscription s = live.get();
            Plan plan = plans.findById(s.getPlanId()).orElseThrow();
            m.put("state", s.getStatus());
            m.put("plan", Map.of("code", plan.getCode(), "name", plan.getName()));
            m.put("priceCents", s.getPriceCents());
            m.put("periodEndsAt", s.getCurrentPeriodEnd().toString());
            m.put("cancelAtPeriodEnd", s.isCancelAtPeriodEnd());
            m.put("trialAvailable", false);
            if (s.isTrial()) {
                m.put("daysLeft", daysLeft(s.getCurrentPeriodEnd(), now));
            }
            if (Subscription.PAST_DUE.equals(s.getStatus())) {
                m.put("pausedOn", s.getPastDueSince().plus(GRACE).toString());
            }
            return m;
        }
        // One free trial per account, not per website, so extra websites can't be used to get more free days.
        boolean trialUsed = subscriptions.trialUsedByAccount(business.getOwnerUserId());
        boolean endedBefore = subscriptions.findFirstByBusinessIdOrderByCreatedAtDesc(businessId).isPresent();
        m.put("state", endedBefore ? Subscription.EXPIRED : "NONE");
        m.put("trialAvailable", !trialUsed);
        return m;
    }

    // ---- customer actions ----

    @Transactional
    public Map<String, Object> startTrial(UUID businessId, String planCode) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        Plan plan = sellablePlan(planCode);
        if (subscriptions.findLive(businessId).isPresent()) {
            throw ApiException.conflict("ALREADY_SUBSCRIBED", "You already have a plan.");
        }
        if (subscriptions.trialUsedByAccount(business.getOwnerUserId())) {
            throw trialUsed();
        }
        Instant now = Instant.now();
        try {
            subscriptions.saveAndFlush(Subscription.trial(businessId, plan.getId(), currentPrice(plan, now), now,
                    now.plus(Duration.ofDays(trialDays))));
        } catch (DataIntegrityViolationException e) {
            throw trialUsed();
        }
        return status(businessId);
    }

    /** Starts a payment for a plan and returns where to send the customer to pay. */
    @Transactional
    public Map<String, Object> subscribe(UUID businessId, String planCode) {
        tenantAccess.requireBusiness(businessId, true);
        Plan plan = sellablePlan(planCode);
        Instant now = Instant.now();
        Optional<Subscription> live = subscriptions.findLive(businessId);
        long amount = live.filter(s -> s.getPlanId().equals(plan.getId()))
                .map(Subscription::getPriceCents)
                .orElseGet(() -> currentPrice(plan, now));

        boolean manual = gateway.isManual();
        String method = manual ? Payment.MANUAL_EFT : Payment.PROVIDER;
        // A bank transfer keeps the same reference until it is paid, so the customer can pay at any time.
        Optional<Payment> open = payments
                .findFirstByBusinessIdAndPurposeAndPlanIdAndStatusAndMethodOrderByCreatedAtDesc(
                        businessId, Payment.SUBSCRIPTION, plan.getId(), Payment.PENDING, method)
                .filter(p -> p.getAmountCents() == amount && (manual || (p.getCheckoutUrl() != null
                        && p.getCreatedAt().isAfter(now.minus(CHECKOUT_REUSE)))));
        if (open.isPresent()) {
            return checkoutView(open.get());
        }

        String description = plan.getName() + " plan, one month";
        Payment payment = new Payment(businessId, Payment.SUBSCRIPTION, amount, method,
                gateway.providerName(), description).forPlan(plan.getId());
        live.ifPresent(s -> payment.attachSubscription(s.getId()));
        if (manual) {
            payment.withCustomerReference(references.forBusiness(businessId));
        }
        PaymentGatewayPort.Checkout checkout = gateway.createCheckout(
                new PaymentGatewayPort.CheckoutRequest(payment.getId(), amount, "ZAR", description));
        payment.attachCheckout(checkout.providerRef(), checkout.redirectUrl());
        payments.save(payment);
        return checkoutView(payment);
    }

    @Transactional
    public Map<String, Object> cancel(UUID businessId) {
        tenantAccess.requireBusiness(businessId, true);
        Subscription s = subscriptions.findLive(businessId)
                .orElseThrow(() -> ApiException.conflict("NO_PLAN", "You don't have a plan to cancel."));
        if (s.isTrial()) {
            throw ApiException.conflict("TRIAL_CANNOT_CANCEL",
                    "Your free trial ends by itself. You will not be charged.");
        }
        s.requestCancellation();
        subscriptions.save(s);
        return status(businessId);
    }

    @Transactional
    public Map<String, Object> keepPlan(UUID businessId) {
        tenantAccess.requireBusiness(businessId, true);
        Subscription s = subscriptions.findLive(businessId)
                .orElseThrow(() -> ApiException.conflict("NO_PLAN", "You don't have a plan."));
        s.undoCancellation();
        subscriptions.save(s);
        return status(businessId);
    }

    // ---- payment results ----

    /** Applies a verified provider event. Safe to call more than once for the same payment. */
    @Transactional
    public void settle(PaymentGatewayPort.PaymentEvent event) {
        Payment found = payments.findByProviderAndProviderRef(gateway.providerName(), event.providerRef())
                .orElse(null);
        if (found == null) {
            log.warn("Payment event for unknown reference {}", event.providerRef());
            return;
        }
        Payment payment = payments.findForUpdate(found.getId()).orElseThrow();
        if (!Payment.PENDING.equals(payment.getStatus()) || event.outcome() == PaymentGatewayPort.Outcome.PENDING) {
            return;
        }
        if (event.outcome() == PaymentGatewayPort.Outcome.PAID && event.amountCents() != null
                && event.amountCents() != payment.getAmountCents()) {
            // Never activate a plan for a different amount than the one we asked for.
            log.error("Payment {} expected {} cents but the provider reports {}. Left pending for review.",
                    payment.getId(), payment.getAmountCents(), event.amountCents());
            return;
        }
        if (event.outcome() == PaymentGatewayPort.Outcome.FAILED) {
            payment.markFailed(event.reason() == null ? "Payment was not completed" : event.reason());
            payments.save(payment);
            announce(payment, false, payment.getFailureReason());
            return;
        }
        payment.markPaid(Instant.now(), null);
        if (Payment.SUBSCRIPTION.equals(payment.getPurpose())) {
            activate(payment);
        }
        payments.save(payment);
        announce(payment, true, null);
    }

    /**
     * Staff confirm that a bank transfer arrived. Only for payments made by EFT; card payments are settled by
     * the provider's own message. Safe to call twice: the second call is refused.
     */
    @Transactional
    public Map<String, Object> confirmManualPayment(UUID paymentId, UUID staffUserId) {
        Payment payment = payments.findForUpdate(paymentId)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that payment."));
        if (!Payment.MANUAL_EFT.equals(payment.getMethod())) {
            throw ApiException.conflict("NOT_MANUAL", "Only bank transfer payments are confirmed by hand.");
        }
        if (!Payment.PENDING.equals(payment.getStatus())) {
            throw ApiException.conflict("PAYMENT_NOT_PENDING", "That payment is already " + payment.getStatus().toLowerCase() + ".");
        }
        payment.markPaid(Instant.now(), staffUserId);
        if (Payment.SUBSCRIPTION.equals(payment.getPurpose())) {
            activate(payment);
        }
        payments.save(payment);
        announce(payment, true, null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("paymentId", payment.getId().toString());
        m.put("status", payment.getStatus());
        return m;
    }

    /** Tells other modules (for example publishing, for a domain purchase) that a payment is final. */
    private void announce(Payment payment, boolean paid, String reason) {
        events.publishEvent(new PaymentSettled(payment.getId(), payment.getBusinessId(), payment.getPurpose(),
                payment.getDomainId(), paid, reason));
    }

    private void activate(Payment payment) {
        Instant now = Instant.now();
        UUID businessId = payment.getBusinessId();
        Plan plan = plans.findById(payment.getPlanId()).orElseThrow();
        Optional<Subscription> live = subscriptions.findLive(businessId);
        Subscription sub;
        if (live.isPresent() && live.get().getPlanId().equals(plan.getId())) {
            // Same plan: the paid month starts when the current period ends, so nothing already
            // given (trial days or paid days) is lost. An overdue plan restarts from today.
            sub = live.get();
            Instant start = sub.getCurrentPeriodEnd().isAfter(now) ? sub.getCurrentPeriodEnd() : now;
            sub.renew(start, Subscription.oneMonthAfter(start));
        } else if (live.isPresent()) {
            sub = live.get();
            sub.changePlan(plan.getId(), payment.getAmountCents(), now, Subscription.oneMonthAfter(now));
        } else {
            sub = new Subscription(businessId, plan.getId(), payment.getAmountCents(), now,
                    Subscription.oneMonthAfter(now), Subscription.SELF_SERVE);
        }
        subscriptions.save(sub);
        payment.attachSubscription(sub.getId());
        site.reinstateIfReason(businessId, PLAN_ENDED);
    }

    /** The signed form for a payment that is still waiting, for providers that need the browser to post it. */
    @Transactional(readOnly = true)
    public Map<String, Object> checkoutForm(UUID paymentId) {
        Payment p = payments.findById(paymentId)
                .filter(x -> gateway.providerName().equals(x.getProvider()) && Payment.PENDING.equals(x.getStatus()))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that payment."));
        PaymentGatewayPort.FormPost form = gateway
                .formPost(new PaymentGatewayPort.CheckoutRequest(p.getId(), p.getAmountCents(), "ZAR", p.getDescription()))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that payment."));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("action", form.action());
        m.put("fields", form.fields());
        return m;
    }

    // ---- test checkout (mock gateway only) ----

    /** What the test checkout page shows. 404 unless the mock gateway is active. */
    @Transactional(readOnly = true)
    public Map<String, Object> testPayment(UUID paymentId) {
        Payment p = testModePayment(paymentId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("amountCents", p.getAmountCents());
        m.put("description", p.getDescription());
        m.put("status", p.getStatus());
        m.put("purpose", p.getPurpose());
        return m;
    }

    /** Lets a tester pay or fail a payment without a real provider. Uses the same path as a webhook. */
    @Transactional
    public Map<String, Object> settleTestPayment(UUID paymentId, boolean paid) {
        Payment p = testModePayment(paymentId);
        settle(new PaymentGatewayPort.PaymentEvent(p.getProviderRef(),
                paid ? PaymentGatewayPort.Outcome.PAID : PaymentGatewayPort.Outcome.FAILED,
                paid ? null : "Cancelled on the test checkout page"));
        return testPayment(paymentId);
    }

    private Payment testModePayment(UUID paymentId) {
        if (!gateway.isTestMode()) {
            throw ApiException.notFound("We couldn't find that payment.");
        }
        return payments.findById(paymentId)
                .filter(p -> gateway.providerName().equals(p.getProvider()))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that payment."));
    }

    // ---- lifecycle (called by the scheduler) ----

    /** Moves trials and plans along and pauses websites that are not paid for. */
    public void runLifecycle() {
        Instant now = Instant.now();
        for (Subscription s : subscriptions.findByStatusAndCurrentPeriodEndLessThanEqual(Subscription.TRIAL, now)) {
            inOwnTransaction(s.getId(), sub -> end(sub, now));
        }
        for (Subscription s : subscriptions.findByStatusAndCurrentPeriodEndLessThanEqual(Subscription.ACTIVE, now)) {
            inOwnTransaction(s.getId(), sub -> {
                if (!Subscription.ACTIVE.equals(sub.getStatus())) {
                    return;
                }
                if (sub.isCancelAtPeriodEnd()) {
                    end(sub, now);
                } else {
                    sub.markPastDue(sub.getCurrentPeriodEnd());
                    subscriptions.save(sub);
                }
            });
        }
        for (Subscription s : subscriptions.findByStatusAndPastDueSinceLessThanEqual(Subscription.PAST_DUE,
                now.minus(GRACE))) {
            inOwnTransaction(s.getId(), sub -> end(sub, now));
        }
    }

    private void end(Subscription sub, Instant now) {
        if (Subscription.EXPIRED.equals(sub.getStatus())) {
            return;
        }
        sub.expire(now);
        subscriptions.save(sub);
        site.suspendForPlan(sub.getBusinessId(), PLAN_ENDED);
        log.info("Subscription {} ended; website paused", sub.getId());
    }

    private void inOwnTransaction(UUID subscriptionId, java.util.function.Consumer<Subscription> action) {
        try {
            tx.executeWithoutResult(status -> subscriptions.findById(subscriptionId).ifPresent(action));
        } catch (RuntimeException e) {
            log.error("Could not update subscription {}", subscriptionId, e);
        }
    }

    // ---- helpers ----

    private Plan sellablePlan(String code) {
        Plan plan = plans.findByCodeAndActiveTrue(code == null ? "" : code.trim().toUpperCase())
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PLAN", "Please choose one of the plans."));
        if (!sellable(plan)) {
            throw ApiException.conflict("PLAN_UNAVAILABLE", "That plan is not available yet.");
        }
        return plan;
    }

    private boolean sellable(Plan plan) {
        return !"ECOMMERCE".equals(plan.getCode()) || flags.isEnabled(FeatureFlags.ECOMMERCE);
    }

    private long currentPrice(Plan plan, Instant at) {
        return prices.findFirstByPlanIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(plan.getId(), at)
                .orElseThrow(() -> new IllegalStateException("No price for plan " + plan.getCode()))
                .getPriceCents();
    }

    private static long daysLeft(Instant end, Instant now) {
        long hours = Duration.between(now, end).toHours();
        return Math.max(0, (hours + 23) / 24);
    }

    private static ApiException trialUsed() {
        return ApiException.conflict("TRIAL_USED",
                "The free trial has already been used on your account. Choose a plan to put this website online.");
    }

    /** Older payments made before every customer had one reference fall back to their own. */
    private String customerReference(Payment p) {
        return p.getCustomerReference() != null ? p.getCustomerReference() : p.getProviderRef();
    }

    private Map<String, Object> checkoutView(Payment p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("paymentId", p.getId().toString());
        m.put("amountCents", p.getAmountCents());
        m.put("redirectUrl", p.getCheckoutUrl());
        m.put("testMode", gateway.isTestMode());
        if (Payment.MANUAL_EFT.equals(p.getMethod())) {
            m.put("manual", true);
            String reference = customerReference(p);
            m.put("reference", reference);
            m.put("bankDetails", gateway.manualInstructions(reference));
        }
        return m;
    }
}
