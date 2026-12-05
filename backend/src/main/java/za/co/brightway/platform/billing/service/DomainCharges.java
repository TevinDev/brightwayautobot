package za.co.brightway.platform.billing.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.billing.domain.Payment;
import za.co.brightway.platform.billing.gateway.PaymentGatewayPort;
import za.co.brightway.platform.billing.repo.PaymentRepository;
import za.co.brightway.platform.publishing.service.PurchasePayments;

/**
 * Takes payment for a domain through the payment gateway. The domain is only registered after the result
 * comes back (see PaymentSettled), so nothing is bought with Brightway's money first. With bank transfers
 * (EFT) that is when staff confirm the money arrived.
 */
@Service
public class DomainCharges implements PurchasePayments {

    private final PaymentRepository payments;
    private final PaymentGatewayPort gateway;
    private final CustomerReferences references;

    public DomainCharges(PaymentRepository payments, PaymentGatewayPort gateway, CustomerReferences references) {
        this.payments = payments;
        this.gateway = gateway;
        this.references = references;
    }

    @Override
    public boolean paysByBankTransfer() {
        return gateway.isManual();
    }

    /** Returns the open payment for this domain if there is one, so a double tap never creates two charges. */
    @Override
    @Transactional
    public Charge chargeForDomain(UUID businessId, UUID domainId, long amountCents, String description) {
        boolean manual = gateway.isManual();
        String method = manual ? Payment.MANUAL_EFT : Payment.PROVIDER;
        Optional<Payment> open = payments.findFirstByDomainIdAndStatusOrderByCreatedAtDesc(domainId, Payment.PENDING)
                .filter(p -> p.getAmountCents() == amountCents && method.equals(p.getMethod())
                        && (manual || p.getCheckoutUrl() != null));
        if (open.isPresent()) {
            return charge(open.get());
        }
        Payment payment = new Payment(businessId, Payment.DOMAIN, amountCents, method,
                gateway.providerName(), description).forDomain(domainId);
        if (manual) {
            payment.withCustomerReference(references.forBusiness(businessId));
        }
        PaymentGatewayPort.Checkout checkout = gateway.createCheckout(
                new PaymentGatewayPort.CheckoutRequest(payment.getId(), amountCents, "ZAR", description));
        payment.attachCheckout(checkout.providerRef(), checkout.redirectUrl());
        payments.save(payment);
        return charge(payment);
    }

    private Charge charge(Payment p) {
        if (!Payment.MANUAL_EFT.equals(p.getMethod())) {
            return new Charge(p.getId(), p.getCheckoutUrl());
        }
        String reference = p.getCustomerReference() != null ? p.getCustomerReference() : p.getProviderRef();
        return new Charge(p.getId(), null, reference, gateway.manualInstructions(reference));
    }
}
