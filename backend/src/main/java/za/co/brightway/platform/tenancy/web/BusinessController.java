package za.co.brightway.platform.tenancy.web;

import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.service.TenantAccess;

@RestController
public class BusinessController {

    private final TenantAccess tenantAccess;

    public BusinessController(TenantAccess tenantAccess) {
        this.tenantAccess = tenantAccess;
    }

    /** Partial update: null fields are left unchanged; blank strings clear a field. */
    public record UpdateBusinessRequest(
            String name,
            String description,
            String whatsappNumber,
            String phoneNumber,
            String email,
            String areaServed,
            Map<String, Object> openingHours) {
    }

    @GetMapping("/api/v1/businesses")
    public ResponseEntity<List<Map<String, Object>>> myBusinesses() {
        List<Map<String, Object>> list = tenantAccess.myBusinesses().stream()
                .map(this::summary)
                .toList();
        return ResponseEntity.ok(list);
    }

    @GetMapping("/api/v1/businesses/{id}")
    public ResponseEntity<Map<String, Object>> getBusiness(@PathVariable UUID id) {
        return ResponseEntity.ok(detail(tenantAccess.requireBusiness(id, false)));
    }

    @PutMapping("/api/v1/businesses/{id}")
    public ResponseEntity<Map<String, Object>> updateBusiness(@PathVariable UUID id,
                                                              @Valid @RequestBody UpdateBusinessRequest request) {
        validate(request);
        Business business = tenantAccess.requireBusiness(id, true);
        if (request.name() != null) {
            business.rename(request.name());
        }
        business.updateProfile(request.description(), request.whatsappNumber(), request.phoneNumber(),
                request.email(), request.areaServed(), request.openingHours());
        tenantAccess.save(business);
        return ResponseEntity.ok(detail(business));
    }

    private void validate(UpdateBusinessRequest request) {
        if (request.description() != null && request.description().length() > 2000) {
            throw ApiException.badRequest("TOO_LONG", "Your description can be up to 2000 characters.");
        }
        if (request.areaServed() != null && request.areaServed().length() > 160) {
            throw ApiException.badRequest("TOO_LONG", "Your area can be up to 160 characters.");
        }
        Map<String, Object> hours = request.openingHours();
        if (hours != null) {
            if (hours.size() > 14) {
                throw ApiException.badRequest("TOO_MANY", "Please keep opening hours to 14 lines or fewer.");
            }
            for (Map.Entry<String, Object> e : hours.entrySet()) {
                if (e.getKey().length() > 40 || !(e.getValue() instanceof String value) || value.length() > 80) {
                    throw ApiException.badRequest("INVALID_HOURS", "Please check your opening hours.");
                }
            }
        }
    }

    private Map<String, Object> summary(Business b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId().toString());
        m.put("name", b.getName());
        m.put("category", b.getCategory().name());
        m.put("status", b.getStatus().name());
        return m;
    }

    private Map<String, Object> detail(Business b) {
        Map<String, Object> m = summary(b);
        m.put("description", b.getDescription());
        m.put("whatsappNumber", b.getWhatsAppNumber());
        m.put("phoneNumber", b.getPhoneNumber());
        m.put("email", b.getEmail());
        m.put("areaServed", b.getAreaServed());
        m.put("openingHours", b.getOpeningHours());
        return m;
    }
}
