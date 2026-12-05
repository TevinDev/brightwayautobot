package za.co.brightway.platform.enquiries.web;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.enquiries.service.EnquiryService;

/** Authenticated, tenant-scoped inbox for business owners. */
@RestController
@RequestMapping("/api/v1/businesses/{id}/enquiries")
public class EnquiryController {

    public record StatusRequest(String status) {
    }

    private final EnquiryService enquiries;

    public EnquiryController(EnquiryService enquiries) {
        this.enquiries = enquiries;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@PathVariable UUID id,
                                                    @RequestParam(required = false) String status) {
        return ResponseEntity.ok(enquiries.list(id, status));
    }

    @PostMapping("/{enquiryId}/status")
    public ResponseEntity<Map<String, Object>> setStatus(@PathVariable UUID id, @PathVariable UUID enquiryId,
                                                         @RequestBody StatusRequest request) {
        return ResponseEntity.ok(enquiries.setStatus(id, enquiryId, request.status()));
    }
}
