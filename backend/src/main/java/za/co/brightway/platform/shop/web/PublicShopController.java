package za.co.brightway.platform.shop.web;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.shop.service.CheckoutService;
import za.co.brightway.platform.site.service.ImageFile;

/**
 * Anonymous shop API used by the business's website. Placing an order is a public POST, so it is
 * covered by the public rate limit (RateLimitFilter).
 */
@RestController
@RequestMapping("/api/v1/public/shops/{subdomain}")
public class PublicShopController {

    private final CheckoutService checkout;

    public PublicShopController(CheckoutService checkout) {
        this.checkout = checkout;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> catalogue(@PathVariable String subdomain) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(30)).cachePublic())
                .body(checkout.catalogue(subdomain));
    }

    @GetMapping("/images/{assetId}")
    public ResponseEntity<byte[]> image(@PathVariable String subdomain, @PathVariable UUID assetId) {
        ImageFile file = checkout.image(subdomain, assetId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .header(HttpHeaders.CONTENT_TYPE, file.mime())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox")
                .body(file.bytes());
    }

    @PostMapping("/orders")
    public ResponseEntity<Map<String, Object>> placeOrder(@PathVariable String subdomain,
                                                          @RequestBody CheckoutService.OrderRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(checkout.placeOrder(subdomain, request));
    }

    /** The confirmation page includes bank details, so it is never cached. */
    @GetMapping("/orders/{token}")
    public ResponseEntity<Map<String, Object>> confirmation(@PathVariable String subdomain, @PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(checkout.confirmation(subdomain, token));
    }
}
