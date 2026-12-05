package za.co.brightway.platform.support.web;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.shared.web.CurrentUser;
import za.co.brightway.platform.support.service.SupportService;

/** The team's support queue. Admins and support staff only (finance staff do not see customer conversations). */
@RestController
@RequestMapping("/api/v1/admin/support")
@PreAuthorize("hasAnyRole('ADMIN','SUPPORT')")
public class StaffSupportController {

    public record Reply(String message) {
    }

    public record StatusRequest(String status) {
    }

    private final SupportService support;

    public StaffSupportController(SupportService support) {
        this.support = support;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> queue(@RequestParam(required = false) String status) {
        return noStore(support.queue(status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> one(@PathVariable UUID id) {
        return noStore(support.staffDetail(id));
    }

    @PostMapping("/{id}/reply")
    public ResponseEntity<Map<String, Object>> reply(@PathVariable UUID id, @RequestBody Reply reply) {
        return noStore(support.staffReply(CurrentUser.get(), id, reply.message()));
    }

    @PostMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> status(@PathVariable UUID id, @RequestBody StatusRequest request) {
        return noStore(support.staffSetStatus(id, request.status()));
    }

    private static ResponseEntity<Map<String, Object>> noStore(Map<String, Object> body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
