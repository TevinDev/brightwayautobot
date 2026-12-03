package za.co.brightway.platform.publishing.web;

import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.publishing.service.AnalyticsService;
import za.co.brightway.platform.publishing.service.DomainService;
import za.co.brightway.platform.shared.error.ApiException;

/** Anonymous endpoints used by the website host router, the TLS terminator and the visit counter. */
@RestController
public class HostController {

    public record VisitRequest(String path) {
    }

    private final DomainService domains;
    private final AnalyticsService analytics;

    public HostController(DomainService domains, AnalyticsService analytics) {
        this.domains = domains;
        this.analytics = analytics;
    }

    /** Which website answers this host name? Used by the Next.js host router. */
    @GetMapping("/api/v1/public/hosts/resolve")
    public ResponseEntity<Map<String, String>> resolve(@RequestParam("host") String host) {
        String subdomain = domains.resolveHost(host)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that website."));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofSeconds(30)).cachePublic())
                .body(Map.of("subdomain", subdomain));
    }

    /**
     * Called by the TLS terminator (Caddy "ask") before it requests a certificate for a host name.
     * Must be reachable only from the internal network: the edge proxy blocks /api/v1/internal/.
     */
    @GetMapping("/api/v1/internal/tls-allowed")
    public ResponseEntity<Void> tlsAllowed(@RequestParam("domain") String domain) {
        return domains.tlsAllowed(domain) ? ResponseEntity.ok().build() : ResponseEntity.notFound().build();
    }

    /** Page-view beacon. Always answers 204 so it never reveals which sites exist. */
    @PostMapping("/api/v1/public/sites/{subdomain}/visit")
    public ResponseEntity<Void> visit(@PathVariable String subdomain,
                                      @RequestBody(required = false) VisitRequest request,
                                      @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        analytics.recordVisit(subdomain, request == null ? null : request.path(), userAgent);
        return ResponseEntity.noContent().build();
    }
}
