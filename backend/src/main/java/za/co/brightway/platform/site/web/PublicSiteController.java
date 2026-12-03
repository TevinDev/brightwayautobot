package za.co.brightway.platform.site.web;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.site.service.SiteService;

/** Anonymous read-only access to published snapshots. Never reads draft data. */
@RestController
@RequestMapping("/api/v1/public/sites")
public class PublicSiteController {

    private final SiteService site;

    public PublicSiteController(SiteService site) {
        this.site = site;
    }

    @GetMapping("/{subdomain}")
    public ResponseEntity<Map<String, Object>> snapshot(@PathVariable String subdomain) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic())
                .body(site.publicSnapshot(subdomain));
    }

    @GetMapping("/{subdomain}/images/{assetId}")
    public ResponseEntity<byte[]> image(@PathVariable String subdomain, @PathVariable UUID assetId) {
        return SiteController.imageResponse(site.publicImage(subdomain, assetId),
                CacheControl.maxAge(Duration.ofHours(1)).cachePublic());
    }
}
