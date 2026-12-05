package za.co.brightway.platform.publishing.web;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.publishing.service.AnalyticsService;
import za.co.brightway.platform.publishing.service.DomainService;

/** Authenticated, tenant-scoped publishing API. Every route resolves the business through TenantAccess. */
@RestController
@RequestMapping("/api/v1/businesses/{id}")
public class DomainController {

    public record ConnectRequest(String domain) {
    }

    private final DomainService domains;
    private final AnalyticsService analytics;

    public DomainController(DomainService domains, AnalyticsService analytics) {
        this.domains = domains;
        this.analytics = analytics;
    }

    @GetMapping("/domains")
    public ResponseEntity<Map<String, Object>> list(@PathVariable UUID id) {
        return ResponseEntity.ok(domains.list(id));
    }

    @GetMapping("/domains/search")
    public ResponseEntity<Map<String, Object>> search(@PathVariable UUID id, @RequestParam("name") String name) {
        return ResponseEntity.ok(domains.search(id, name));
    }

    @GetMapping("/domains/suggest")
    public ResponseEntity<Map<String, Object>> suggest(@PathVariable UUID id, @RequestParam("name") String name) {
        return ResponseEntity.ok(domains.suggest(id, name));
    }

    @PostMapping("/domains/connect")
    public ResponseEntity<Map<String, Object>> connect(@PathVariable UUID id, @RequestBody ConnectRequest request) {
        return ResponseEntity.ok(domains.connect(id, request.domain()));
    }

    @PostMapping("/domains/buy")
    public ResponseEntity<Map<String, Object>> buy(@PathVariable UUID id,
                                                   @RequestBody DomainService.BuyRequest request) {
        return ResponseEntity.ok(domains.buy(id, request));
    }

    @PostMapping("/domains/{domainId}/pay")
    public ResponseEntity<Map<String, Object>> pay(@PathVariable UUID id, @PathVariable UUID domainId) {
        return ResponseEntity.ok(domains.pay(id, domainId));
    }

    @PostMapping("/domains/{domainId}/verify")
    public ResponseEntity<Map<String, Object>> verify(@PathVariable UUID id, @PathVariable UUID domainId) {
        return ResponseEntity.ok(domains.verify(id, domainId));
    }

    @PostMapping("/domains/{domainId}/use-for-website")
    public ResponseEntity<Map<String, Object>> useForWebsite(@PathVariable UUID id, @PathVariable UUID domainId) {
        return ResponseEntity.ok(domains.useForWebsite(id, domainId));
    }

    @DeleteMapping("/domains/{domainId}")
    public ResponseEntity<Map<String, Object>> remove(@PathVariable UUID id, @PathVariable UUID domainId) {
        return ResponseEntity.ok(domains.remove(id, domainId));
    }

    @GetMapping("/analytics")
    public ResponseEntity<Map<String, Object>> analytics(@PathVariable UUID id,
                                                         @RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(analytics.stats(id, days));
    }
}
