package za.co.brightway.platform.admin.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.admin.service.AdminOverviewService;
import za.co.brightway.platform.admin.service.AdminService;
import za.co.brightway.platform.shared.web.CurrentUser;

/**
 * Staff API. /api/v1/admin/** already requires a staff role (SecurityConfig); each route narrows it further:
 * support and admins handle customers and websites, finance and admins see payments, only admins change settings.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    public record SuspendRequest(String reason) {
    }

    public record FlagRequest(Boolean enabled) {
    }

    private final AdminService admin;
    private final AdminOverviewService overview;

    public AdminController(AdminService admin, AdminOverviewService overview) {
        this.admin = admin;
        this.overview = overview;
    }

    /** The staff landing page: platform numbers. Each role receives only the sections it may see. */
    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> overview() {
        return noStore(overview.overview(role()));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me() {
        return noStore(Map.of("role", role()));
    }

    @GetMapping("/customers")
    @PreAuthorize("hasAnyRole('ADMIN','SUPPORT')")
    public ResponseEntity<List<Map<String, Object>>> customers(@RequestParam(required = false) String q) {
        return noStore(admin.searchCustomers(q));
    }

    @PostMapping("/businesses/{id}/suspend")
    @PreAuthorize("hasAnyRole('ADMIN','SUPPORT')")
    public ResponseEntity<Map<String, Object>> suspend(@PathVariable UUID id, @RequestBody SuspendRequest request,
                                                       HttpServletRequest http) {
        return noStore(admin.suspend(actor(http), id, request.reason()));
    }

    @PostMapping("/businesses/{id}/reinstate")
    @PreAuthorize("hasAnyRole('ADMIN','SUPPORT')")
    public ResponseEntity<Map<String, Object>> reinstate(@PathVariable UUID id, HttpServletRequest http) {
        return noStore(admin.reinstate(actor(http), id));
    }

    @GetMapping("/payments")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE')")
    public ResponseEntity<List<Map<String, Object>>> payments(@RequestParam(required = false) String status,
                                                              @RequestParam(required = false) String reference) {
        return noStore(admin.payments(status, reference));
    }

    @PostMapping("/payments/{id}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE')")
    public ResponseEntity<Map<String, Object>> confirmPayment(@PathVariable UUID id, HttpServletRequest http) {
        return noStore(admin.confirmPayment(actor(http), id));
    }

    @GetMapping("/flags")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> flags() {
        return noStore(admin.flags());
    }

    @PostMapping("/flags/{key}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> setFlag(@PathVariable String key, @RequestBody FlagRequest request,
                                                       HttpServletRequest http) {
        if (request.enabled() == null) {
            throw za.co.brightway.platform.shared.error.ApiException.badRequest("INVALID_REQUEST",
                    "Say whether the setting should be on or off.");
        }
        return noStore(admin.setFlag(actor(http), key, request.enabled()));
    }

    @GetMapping("/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> audit(@RequestParam(defaultValue = "50") int limit) {
        return noStore(admin.auditTrail(limit));
    }

    @GetMapping("/audit/verify")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> verifyAudit() {
        var v = admin.verifyAudit();
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("intact", v.intact());
        out.put("rowsChecked", v.rowsChecked());
        out.put("firstBrokenSeq", v.firstBrokenSeq());
        return noStore(out);
    }

    private static AdminService.Actor actor(HttpServletRequest http) {
        return new AdminService.Actor(CurrentUser.get(), role(), http.getRemoteAddr());
    }

    private static String role() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return "UNKNOWN";
        }
        for (GrantedAuthority a : auth.getAuthorities()) {
            String name = a.getAuthority();
            if (name.equals("ROLE_ADMIN") || name.equals("ROLE_SUPPORT") || name.equals("ROLE_FINANCE")) {
                return name.substring("ROLE_".length());
            }
        }
        return "UNKNOWN";
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
