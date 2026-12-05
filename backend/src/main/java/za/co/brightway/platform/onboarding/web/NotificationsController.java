package za.co.brightway.platform.onboarding.web;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.enquiries.service.EnquiryService;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.shared.web.CurrentUser;
import za.co.brightway.platform.support.service.SupportService;

/** Small counts for the menu: support replies not yet read, and new website messages for the chosen website. */
@RestController
public class NotificationsController {

    private final SupportService support;
    private final EnquiryService enquiries;

    public NotificationsController(SupportService support, EnquiryService enquiries) {
        this.support = support;
        this.enquiries = enquiries;
    }

    @GetMapping("/api/v1/me/notifications")
    public ResponseEntity<Map<String, Object>> counts(@RequestParam(required = false) UUID businessId) {
        long newEnquiries = 0;
        if (businessId != null) {
            try {
                newEnquiries = enquiries.newCount(businessId);
            } catch (ApiException e) {
                newEnquiries = 0; // not one of this person's websites: show nothing rather than fail the menu
            }
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("supportUnread", support.unreadCount(CurrentUser.get()));
        body.put("newEnquiries", newEnquiries);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
