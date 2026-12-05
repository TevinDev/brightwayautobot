package za.co.brightway.platform.enquiries.web;

import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.enquiries.service.EnquiryService;

/** Anonymous contact form for a published website. A public POST, so the public rate limit applies. */
@RestController
@RequestMapping("/api/v1/public/sites/{subdomain}/enquiries")
public class PublicEnquiryController {

    private final EnquiryService enquiries;

    public PublicEnquiryController(EnquiryService enquiries) {
        this.enquiries = enquiries;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> send(@PathVariable String subdomain,
                                                    @RequestBody EnquiryService.Request request) {
        enquiries.submit(subdomain, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("sent", true));
    }
}
