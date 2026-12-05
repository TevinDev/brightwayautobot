package za.co.brightway.platform.billing.web;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.billing.gateway.PaymentGatewayPort;
import za.co.brightway.platform.billing.service.BillingService;

/** Payment provider callbacks, and the test checkout used while the mock gateway is active. */
@RestController
public class PaymentWebhookController {

    public record TestResult(Boolean paid) {
    }

    private final PaymentGatewayPort gateway;
    private final BillingService billing;

    public PaymentWebhookController(PaymentGatewayPort gateway, BillingService billing) {
        this.gateway = gateway;
        this.billing = billing;
    }

    /** Open to the internet. The gateway adapter checks the provider's signature; a bad one gets 400. */
    @PostMapping("/api/v1/payments/webhook")
    public ResponseEntity<Void> webhook(@RequestBody String rawBody, HttpServletRequest request) {
        Map<String, String> headers = new HashMap<>();
        request.getHeaderNames().asIterator()
                .forEachRemaining(n -> headers.put(n.toLowerCase(Locale.ROOT), request.getHeader(n)));
        return gateway.parseWebhook(rawBody, headers)
                .map(event -> {
                    billing.settle(event);
                    return ResponseEntity.ok().<Void>build();
                })
                .orElseGet(() -> ResponseEntity.badRequest().build());
    }

    /** The signed form the checkout page posts to the provider (PayFast). 404 for providers without one. */
    @GetMapping("/api/v1/public/payments/checkout/{paymentId}")
    public ResponseEntity<Map<String, Object>> checkoutForm(@PathVariable UUID paymentId) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(billing.checkoutForm(paymentId));
    }

    /** Test checkout page data. 404 when a real provider is configured. */
    @GetMapping("/api/v1/public/payments/test/{paymentId}")
    public ResponseEntity<Map<String, Object>> testPayment(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(billing.testPayment(paymentId));
    }

    /** Test checkout result. 404 when a real provider is configured, so it can never fake a real payment. */
    @PostMapping("/api/v1/public/payments/test/{paymentId}")
    public ResponseEntity<Map<String, Object>> settleTest(@PathVariable UUID paymentId,
                                                          @RequestBody TestResult result) {
        return ResponseEntity.ok(billing.settleTestPayment(paymentId, Boolean.TRUE.equals(result.paid())));
    }
}
