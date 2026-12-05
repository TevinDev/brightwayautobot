package za.co.brightway.platform.billing.gateway;

import jakarta.annotation.PostConstruct;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.payment.payfast.PayfastClient;
import za.co.brightway.platform.shared.payment.payfast.PayfastSupport;
import za.co.brightway.platform.shared.payment.payfast.PayfastSupport.Credentials;

/**
 * PayFast hosted checkout for Brightway's own charges (plans and domains). Money goes to Brightway's
 * PayFast account. The customer's browser posts a signed form to PayFast, pays there, and PayFast tells
 * us the result with a signed notification (ITN).
 *
 * <p>A notification is accepted only when its signature matches, PayFast confirms it sent it, and
 * (in BillingService) the amount equals what we asked for.
 */
@Component
@ConditionalOnProperty(name = "brightway.payments.provider", havingValue = "payfast")
public class PayfastGateway implements PaymentGatewayPort {

    private static final Logger log = LoggerFactory.getLogger(PayfastGateway.class);

    private final PayfastClient client;
    private final Credentials credentials;
    private final String frontendBase;

    public PayfastGateway(PayfastClient client, AppProperties props,
                          @Value("${brightway.payments.payfast.merchant-id:}") String merchantId,
                          @Value("${brightway.payments.payfast.merchant-key:}") String merchantKey,
                          @Value("${brightway.payments.payfast.passphrase:}") String passphrase) {
        this.client = client;
        this.credentials = new Credentials(merchantId, merchantKey, passphrase, client.sandbox());
        this.frontendBase = props.mail().baseUrl();
    }

    @PostConstruct
    void check() {
        if (!credentials.complete()) {
            throw new IllegalStateException("PayFast is selected but PAYFAST_MERCHANT_ID, PAYFAST_MERCHANT_KEY "
                    + "and PAYFAST_PASSPHRASE are not all set.");
        }
        if (credentials.sandbox()) {
            log.warn("PayFast SANDBOX is active. No real payments are taken. Set PAYFAST_SANDBOX=false to go live.");
        }
    }

    @Override
    public String providerName() {
        return "payfast";
    }

    @Override
    public boolean isTestMode() {
        return credentials.sandbox();
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        // The reference we give PayFast is our payment id, so notifications map straight back to it.
        return new Checkout(request.paymentId().toString(), frontendBase + "/pay/payfast?payment=" + request.paymentId());
    }

    @Override
    public Optional<FormPost> formPost(CheckoutRequest r) {
        PayfastSupport.Form form = PayfastSupport.checkout(credentials,
                frontendBase + "/billing?payment=" + r.paymentId() + "&result=return",
                frontendBase + "/billing?payment=" + r.paymentId() + "&result=cancelled",
                client.apiBaseUrl() + "/api/v1/payments/webhook",
                null, null, r.paymentId().toString(), r.amountCents(), "Brightway Digital", r.description());
        return Optional.of(new FormPost(form.action(), form.fields()));
    }

    @Override
    public Optional<PaymentEvent> parseWebhook(String rawBody, Map<String, String> headers) {
        Optional<PayfastSupport.Itn> itn = PayfastSupport.verifyItn(rawBody, credentials);
        if (itn.isEmpty() || itn.get().paymentId().isBlank()) {
            return Optional.empty();
        }
        if (!client.confirm(credentials, itn.get().paramString())) {
            log.warn("PayFast did not confirm notification for {}", itn.get().paymentId());
            return Optional.empty();
        }
        PayfastSupport.Itn n = itn.get();
        return Optional.of(switch (n.status()) {
            case "COMPLETE" -> new PaymentEvent(n.paymentId(), Outcome.PAID, null, n.amountGrossCents());
            case "FAILED", "CANCELLED" -> new PaymentEvent(n.paymentId(), Outcome.FAILED,
                    "The payment was " + n.status().toLowerCase() + " at PayFast", null);
            default -> new PaymentEvent(n.paymentId(), Outcome.PENDING, null, null);
        });
    }
}
