package za.co.brightway.platform.tenancy.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.service.TenantAccess;

@RestController
public class BusinessController {

    private final TenantAccess tenantAccess;
    private final za.co.brightway.platform.tenancy.repo.BusinessRepository businessRepository;

    public BusinessController(TenantAccess tenantAccess,
                              za.co.brightway.platform.tenancy.repo.BusinessRepository businessRepository) {
        this.tenantAccess = tenantAccess;
        this.businessRepository = businessRepository;
    }

    public record UpdateBusinessRequest(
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
        Business business = tenantAccess.requireBusiness(id, true);
        business.updateProfile(request.description(), request.whatsappNumber(), request.phoneNumber(),
                request.email(), request.areaServed(), request.openingHours());
        businessRepository.save(business);
        return ResponseEntity.ok(detail(business));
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
