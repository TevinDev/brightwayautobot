package za.co.brightway.platform.support.web;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.shared.web.CurrentUser;
import za.co.brightway.platform.support.service.SupportService;

/** A signed-in customer's own support requests, plus the public help articles. */
@RestController
@RequestMapping("/api/v1")
public class SupportController {

    public record NewRequest(UUID businessId, String subject, String message) {
    }

    public record Reply(String message) {
    }

    private final SupportService support;

    public SupportController(SupportService support) {
        this.support = support;
    }

    @GetMapping("/public/faq")
    public ResponseEntity<List<Map<String, Object>>> faq() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(support.faq());
    }

    @GetMapping("/support/requests")
    public ResponseEntity<Map<String, Object>> mine() {
        return noStore(support.mine(CurrentUser.get()));
    }

    @PostMapping("/support/requests")
    public ResponseEntity<Map<String, Object>> open(@RequestBody NewRequest request) {
        return noStore(support.open(CurrentUser.get(), request.businessId(), request.subject(), request.message()));
    }

    @GetMapping("/support/requests/{id}")
    public ResponseEntity<Map<String, Object>> one(@PathVariable UUID id) {
        return noStore(support.mineById(CurrentUser.get(), id));
    }

    @PostMapping("/support/requests/{id}/reply")
    public ResponseEntity<Map<String, Object>> reply(@PathVariable UUID id, @RequestBody Reply reply) {
        return noStore(support.customerReply(CurrentUser.get(), id, reply.message()));
    }

    private static ResponseEntity<Map<String, Object>> noStore(Map<String, Object> body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
