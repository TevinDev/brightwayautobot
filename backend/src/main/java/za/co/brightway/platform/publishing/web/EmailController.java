package za.co.brightway.platform.publishing.web;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.publishing.service.EmailSetupService;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.shared.flags.FeatureFlags;

/** Authenticated, tenant-scoped business email setup. Every route resolves the business through TenantAccess. */
@RestController
@RequestMapping("/api/v1/businesses/{id}/email")
public class EmailController {

    private final EmailSetupService email;
    private final FeatureFlags flags;

    public EmailController(EmailSetupService email, FeatureFlags flags) {
        this.email = email;
        this.flags = flags;
    }

    /** Business email is switched off (Admin > Settings > business_email) while there is no provider. */
    private void requireOn() {
        if (!flags.isEnabled(FeatureFlags.BUSINESS_EMAIL)) {
            throw ApiException.notFound("Business email isn't available yet.");
        }
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> overview(@PathVariable UUID id) {
        requireOn();
        return ResponseEntity.ok(email.overview(id));
    }

    @PostMapping("/{domainId}/check")
    public ResponseEntity<Map<String, Object>> check(@PathVariable UUID id, @PathVariable UUID domainId) {
        requireOn();
        return ResponseEntity.ok(email.check(id, domainId));
    }
}
