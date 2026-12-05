package za.co.brightway.platform.billing.gateway;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Payment provider integration. Hosted-checkout style: Brightway never sees card details. The customer is
 * sent to the provider's page, and the provider tells us the outcome through a signed webhook.
 * A real provider (for example PayFast, Paystack or Yoco) implements this interface.
 */
public interface PaymentGatewayPort {

    String providerName();

    /** True for the development mock. Surfaced to the UI so it can show a "Test mode" notice. */
    boolean isTestMode();

    Checkout createCheckout(CheckoutRequest request);

    /**
     * Verifies the provider's signature and reads the event. Empty when the signature is wrong or
     * the body cannot be understood. Header names are lower case.
     */
    Optional<PaymentEvent> parseWebhook(String rawBody, Map<String, String> headers);

    /**
     * For providers that take a signed form posted from the customer's browser instead of a plain link.
     * Empty for providers that don't work that way.
     */
    default Optional<FormPost> formPost(CheckoutRequest request) {
        return Optional.empty();
    }

    /**
     * True when money is paid outside the website (bank transfer) and staff confirm it by hand.
     * Such payments are stored with method MANUAL_EFT and the customer gets {@link #manualInstructions}.
     */
    default boolean isManual() {
        return false;
    }

    /** What the customer needs to make the transfer: bank details and their own payment reference. */
    default Map<String, String> manualInstructions(String reference) {
        return Map.of();
    }

    record CheckoutRequest(UUID paymentId, long amountCents, String currency, String description) {
    }

    record FormPost(String action, Map<String, String> fields) {
    }

    record Checkout(String providerRef, String redirectUrl) {
    }

    /** PENDING: the provider has not finished yet, nothing to do until a later event. */
    enum Outcome { PAID, FAILED, PENDING }

    /** {@code amountCents} is what the provider says it collected, or null when the provider doesn't say. */
    record PaymentEvent(String providerRef, Outcome outcome, String reason, Long amountCents) {

        public PaymentEvent(String providerRef, Outcome outcome, String reason) {
            this(providerRef, outcome, reason, null);
        }
    }
}
