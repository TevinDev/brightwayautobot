package za.co.brightway.platform.billing.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import za.co.brightway.platform.shared.config.AppProperties;

/**
 * DEVELOPMENT AND TEST ONLY. No money moves. The "checkout" is a test page that lets a tester choose
 * paid or failed, which feeds the same settlement path as a real provider's webhook.
 */
@Component
@ConditionalOnProperty(name = "brightway.payments.provider", havingValue = "mock", matchIfMissing = true)
public class MockGateway implements PaymentGatewayPort {

    private static final Logger log = LoggerFactory.getLogger(MockGateway.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String frontendBase;
    private final String webhookSecret;

    public MockGateway(AppProperties props,
                       @Value("${brightway.payments.webhook-secret:dev-webhook-secret-change-me}") String webhookSecret) {
        this.frontendBase = props.mail().baseUrl();
        this.webhookSecret = webhookSecret;
    }

    @PostConstruct
    void warn() {
        log.warn("MOCK payment gateway is active. No real payments are taken. Set brightway.payments.provider "
                + "to a real adapter before charging customers.");
    }

    @Override
    public String providerName() {
        return "mock";
    }

    @Override
    public boolean isTestMode() {
        return true;
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        return new Checkout("mock_" + request.paymentId(), frontendBase + "/pay/mock?payment=" + request.paymentId());
    }

    @Override
    public Optional<PaymentEvent> parseWebhook(String rawBody, Map<String, String> headers) {
        String signature = headers.get("x-mock-signature");
        if (signature == null || !MessageDigest.isEqual(
                sign(rawBody).getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        try {
            JsonNode body = JSON.readTree(rawBody);
            String ref = body.path("providerRef").asText("");
            String outcome = body.path("outcome").asText("");
            if (ref.isBlank() || !(outcome.equals("PAID") || outcome.equals("FAILED"))) {
                return Optional.empty();
            }
            return Optional.of(new PaymentEvent(ref, Outcome.valueOf(outcome), body.path("reason").asText(null)));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** Signature the mock expects. Exposed so tests can build a valid webhook. */
    public String sign(String rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
