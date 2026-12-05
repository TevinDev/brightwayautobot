package za.co.brightway.platform.enquiries.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.enquiries.domain.Enquiry;
import za.co.brightway.platform.enquiries.repo.EnquiryRepository;
import za.co.brightway.platform.shared.account.AccountDirectory;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.site.service.SiteLookup;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.repo.BusinessRepository;
import za.co.brightway.platform.tenancy.service.TenantAccess;

/**
 * Contact-form messages. Visitors submit anonymously to a published website; owners read them in
 * their own business only (TenantAccess). Text is stored as plain text and escaped wherever it is shown.
 */
@Service
public class EnquiryService {

    static final int MAX_NAME = 120;
    static final int MAX_CONTACT = 160;
    static final int MAX_MESSAGE = 2000;
    /** Stops one website from being flooded with messages. */
    static final int MAX_PER_DAY = 50;

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");

    public record Request(String name, String contact, String message, String website) {
    }

    private final SiteLookup sites;
    private final BusinessRepository businesses;
    private final EnquiryRepository enquiries;
    private final TenantAccess tenantAccess;
    private final AccountDirectory accounts;
    private final EnquiryNotifications notifications;

    public EnquiryService(SiteLookup sites, BusinessRepository businesses, EnquiryRepository enquiries,
                          TenantAccess tenantAccess, AccountDirectory accounts, EnquiryNotifications notifications) {
        this.sites = sites;
        this.businesses = businesses;
        this.enquiries = enquiries;
        this.tenantAccess = tenantAccess;
        this.accounts = accounts;
        this.notifications = notifications;
    }

    // ---- visitor side ----

    @Transactional
    public void submit(String subdomain, Request r) {
        var site = sites.bySubdomain(subdomain == null ? "" : subdomain)
                .filter(s -> s.published() && !s.suspended())
                .orElseThrow(() -> ApiException.notFound("We couldn't find that website."));
        if (r == null) {
            throw bad("Please fill in your name, how we can reach you, and your message.");
        }
        if (r.website() != null && !r.website().isBlank()) {
            return; // Honeypot field people never see. Pretend it worked so bots learn nothing.
        }
        String name = oneLine(r.name(), MAX_NAME);
        String contact = oneLine(r.contact(), MAX_CONTACT);
        String message = multiLine(r.message(), MAX_MESSAGE);
        if (name.isEmpty()) {
            throw bad("Please tell us your name.");
        }
        if (!validContact(contact)) {
            throw bad("Please give an email address or phone number so we can reply.");
        }
        if (message.length() < 3) {
            throw bad("Please write a short message.");
        }
        if (enquiries.countByBusinessIdAndCreatedAtAfter(site.businessId(), Instant.now().minus(Duration.ofDays(1)))
                >= MAX_PER_DAY) {
            throw ApiException.tooManyRequests("This website can't take more messages right now. Please try again tomorrow.");
        }
        enquiries.save(new Enquiry(site.businessId(), site.websiteId(), name, contact, message));

        Business business = businesses.findById(site.businessId()).orElse(null);
        if (business != null) {
            Set<String> to = new LinkedHashSet<>();
            accounts.emailOf(business.getOwnerUserId()).ifPresent(to::add);
            if (business.getEmail() != null) {
                to.add(business.getEmail());
            }
            to.forEach(a -> notifications.newEnquiry(a, business.getName(), name, contact, message));
        }
    }

    // ---- owner side ----

    @Transactional(readOnly = true)
    public Map<String, Object> list(UUID businessId, String status) {
        tenantAccess.requireBusiness(businessId, false);
        String wanted = status == null || status.isBlank() ? null : status.toUpperCase();
        if (wanted != null && !Enquiry.STATUSES.contains(wanted)) {
            throw bad("That filter isn't available.");
        }
        List<Enquiry> rows = wanted == null
                ? enquiries.findTop200ByBusinessIdOrderByCreatedAtDesc(businessId)
                : enquiries.findTop200ByBusinessIdAndStatusOrderByCreatedAtDesc(businessId, wanted);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", rows.stream().map(EnquiryService::view).toList());
        out.put("newCount", enquiries.countByBusinessIdAndStatus(businessId, Enquiry.NEW));
        return out;
    }

    /** New (unread) enquiries for a website the current user belongs to. */
    @Transactional(readOnly = true)
    public long newCount(UUID businessId) {
        tenantAccess.requireBusiness(businessId, false);
        return enquiries.countByBusinessIdAndStatus(businessId, Enquiry.NEW);
    }

    @Transactional
    public Map<String, Object> setStatus(UUID businessId, UUID enquiryId, String status) {
        tenantAccess.requireBusiness(businessId, true);
        String wanted = status == null ? "" : status.toUpperCase();
        if (!Enquiry.STATUSES.contains(wanted)) {
            throw bad("That status isn't available.");
        }
        Enquiry e = enquiries.findByIdAndBusinessId(enquiryId, businessId)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that message."));
        e.setStatus(wanted);
        return view(enquiries.save(e));
    }

    // ---- helpers ----

    static Map<String, Object> view(Enquiry e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("name", e.getName());
        m.put("contact", e.getContact());
        m.put("message", e.getMessage());
        m.put("status", e.getStatus());
        m.put("createdAt", e.getCreatedAt());
        return m;
    }

    static boolean validContact(String contact) {
        if (contact == null || contact.isEmpty()) {
            return false;
        }
        if (contact.contains("@")) {
            return EMAIL.matcher(contact).matches();
        }
        long digits = contact.chars().filter(Character::isDigit).count();
        boolean onlyPhoneChars = contact.matches("[0-9 +()\\-]+");
        return onlyPhoneChars && digits >= 9 && digits <= 15;
    }

    /** Removes control characters (including line breaks), collapses spaces and caps the length. */
    static String oneLine(String value, int max) {
        if (value == null) {
            return "";
        }
        String s = value.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        return s.length() > max ? s.substring(0, max).trim() : s;
    }

    /** Keeps line breaks but removes other control characters, then caps the length. */
    static String multiLine(String value, int max) {
        if (value == null) {
            return "";
        }
        String s = value.replace("\r\n", "\n").replace('\r', '\n')
                .replaceAll("[\\p{Cntrl}&&[^\n]]", " ").replaceAll("\n{3,}", "\n\n").trim();
        return s.length() > max ? s.substring(0, max).trim() : s;
    }

    private static ApiException bad(String message) {
        return ApiException.badRequest("INVALID_ENQUIRY", message);
    }
}
