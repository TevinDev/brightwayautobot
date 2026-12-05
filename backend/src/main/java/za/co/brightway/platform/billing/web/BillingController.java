package za.co.brightway.platform.billing.web;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.billing.service.BillingService;

/** Plans, free trial and subscription for one business. Every route resolves the business through TenantAccess. */
@RestController
public class BillingController {

    public record PlanRequest(String planCode) {
    }

    private final BillingService billing;

    public BillingController(BillingService billing) {
        this.billing = billing;
    }

    /** Public price list. */
    @GetMapping("/api/v1/plans")
    public ResponseEntity<Map<String, Object>> plans() {
        return ResponseEntity.ok(billing.catalogue());
    }

    @GetMapping("/api/v1/businesses/{id}/billing")
    public ResponseEntity<Map<String, Object>> status(@PathVariable UUID id) {
        return ResponseEntity.ok(billing.status(id));
    }

    @PostMapping("/api/v1/businesses/{id}/billing/trial")
    public ResponseEntity<Map<String, Object>> startTrial(@PathVariable UUID id, @RequestBody PlanRequest request) {
        return ResponseEntity.ok(billing.startTrial(id, request.planCode()));
    }

    @PostMapping("/api/v1/businesses/{id}/billing/subscribe")
    public ResponseEntity<Map<String, Object>> subscribe(@PathVariable UUID id, @RequestBody PlanRequest request) {
        return ResponseEntity.ok(billing.subscribe(id, request.planCode()));
    }

    @PostMapping("/api/v1/businesses/{id}/billing/cancel")
    public ResponseEntity<Map<String, Object>> cancel(@PathVariable UUID id) {
        return ResponseEntity.ok(billing.cancel(id));
    }

    @PostMapping("/api/v1/businesses/{id}/billing/keep")
    public ResponseEntity<Map<String, Object>> keep(@PathVariable UUID id) {
        return ResponseEntity.ok(billing.keepPlan(id));
    }
}
