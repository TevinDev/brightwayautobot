package za.co.brightway.platform.publishing.service;

import java.util.Map;
import java.util.UUID;

/**
 * How publishing asks for money without depending on billing. Billing implements this.
 * The domain is registered only after the payment is confirmed (see DomainPurchases).
 */
public interface PurchasePayments {

    Charge chargeForDomain(UUID businessId, UUID domainId, long amountCents, String description);

    /**
     * True when customers pay by bank transfer and staff confirm the money by hand. Transfers take a few days to
     * show, so an unpaid domain is held for longer.
     */
    boolean paysByBankTransfer();

    /**
     * Where to send the customer to pay. For a bank transfer there is no page: {@code redirectUrl} is null and
     * {@code bankDetails} holds the account to pay into and the customer's own {@code reference}.
     */
    record Charge(UUID paymentId, String redirectUrl, String reference, Map<String, String> bankDetails) {

        public Charge(UUID paymentId, String redirectUrl) {
            this(paymentId, redirectUrl, null, null);
        }

        public boolean manual() {
            return bankDetails != null;
        }
    }
}
