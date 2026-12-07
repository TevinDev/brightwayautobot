package za.co.brightway.platform.support.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import za.co.brightway.platform.shared.account.AccountDirectory;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.support.domain.SupportMessage;
import za.co.brightway.platform.support.domain.SupportRequest;
import za.co.brightway.platform.support.repo.SupportMessageRepository;
import za.co.brightway.platform.support.repo.SupportRequestRepository;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.repo.BusinessRepository;
import za.co.brightway.platform.tenancy.service.TenantAccess;

/**
 * Support requests. Customers see only their own requests (and can only open one for a website they belong to).
 * Staff access is restricted to the ADMIN and SUPPORT roles by the controller.
 */
@Service
public class SupportService {

    static final int MAX_SUBJECT = 160;
    static final int MAX_MESSAGE = 4000;
    /** Stops one account from flooding the team. */
    static final int MAX_PER_DAY = 10;
    static final int MAX_UNRESOLVED = 20;

    private final SupportRequestRepository requests;
    private final SupportMessageRepository messages;
    private final TenantAccess tenantAccess;
    private final BusinessRepository businesses;
    private final AccountDirectory accounts;
    private final SupportNotifications notifications;
    private final JdbcTemplate jdbc;
    private final SupportAiResponder aiResponder;

    public SupportService(SupportRequestRepository requests, SupportMessageRepository messages,
                          TenantAccess tenantAccess, BusinessRepository businesses, AccountDirectory accounts,
                          SupportNotifications notifications, JdbcTemplate jdbc, SupportAiResponder aiResponder) {
        this.requests = requests;
        this.messages = messages;
        this.tenantAccess = tenantAccess;
        this.businesses = businesses;
        this.accounts = accounts;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.aiResponder = aiResponder;
    }

    // ---- public help articles ----

    @Transactional(readOnly = true)
    public List<Map<String, Object>> faq() {
        return jdbc.query("SELECT question, answer FROM faq_items WHERE active = TRUE ORDER BY sort_order, question",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("question", rs.getString("question"));
                    m.put("answer", rs.getString("answer"));
                    return m;
                });
    }

    // ---- customer side ----

    @Transactional
    public Map<String, Object> open(UUID userId, UUID businessId, String subject, String message) {
        Business business = tenantAccess.requireBusiness(businessId, false);
        String cleanSubject = oneLine(subject, MAX_SUBJECT);
        String cleanMessage = multiLine(message, MAX_MESSAGE);
        if (cleanSubject.length() < 3) {
            throw bad("Please give your request a short title.");
        }
        if (cleanMessage.length() < 5) {
            throw bad("Please tell us how we can help.");
        }
        if (requests.countByUserIdAndCreatedAtAfter(userId, Instant.now().minus(Duration.ofDays(1))) >= MAX_PER_DAY
                || requests.countByUserIdAndStatusNot(userId, SupportRequest.RESOLVED) >= MAX_UNRESOLVED) {
            throw ApiException.tooManyRequests("You have a lot of open requests. Please add to an existing one "
                    + "and we will get back to you.");
        }
        SupportRequest request = requests.save(new SupportRequest(business.getId(), userId, cleanSubject));
        messages.save(new SupportMessage(request.getId(), userId, false, cleanMessage));
        notifications.toTeam(cleanSubject, business.getName(), accounts.emailOf(userId).orElse(""), cleanMessage, true);
        aiAfterCommit(request.getId());
        return detail(request);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> mine(UUID userId) {
        List<SupportRequest> rows = requests.findTop100ByUserIdOrderByUpdatedAtDesc(userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", rows.stream().map(r -> {
            Map<String, Object> m = summary(r, null);
            SupportMessage last = messages.findFirstByRequestIdOrderByCreatedAtDesc(r.getId());
            m.put("unread", last != null && last.isFromStaff()
                    && (r.getCustomerSeenAt() == null || last.getCreatedAt().isAfter(r.getCustomerSeenAt())));
            return m;
        }).toList());
        return out;
    }

    @Transactional
    public Map<String, Object> mineById(UUID userId, UUID requestId) {
        SupportRequest request = requests.findByIdAndUserId(requestId, userId).orElseThrow(SupportService::missing);
        markSeen(request.getId());
        return detail(request);
    }

    /** Requests with a reply from Brightway (team or assistant) the customer has not opened yet. */
    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        Long n = jdbc.queryForObject(UNREAD_SQL, Long.class, userId);
        return n == null ? 0 : n;
    }

    private static final String UNREAD_SQL = "SELECT count(*) FROM support_requests r WHERE r.user_id = ? AND EXISTS ("
            + "SELECT 1 FROM support_messages m WHERE m.request_id = r.id AND m.from_staff "
            + "AND m.created_at > COALESCE(r.customer_seen_at, '-infinity'::timestamptz))";

    private void markSeen(UUID requestId) {
        jdbc.update("UPDATE support_requests SET customer_seen_at = now() WHERE id = ?", requestId);
    }

    @Transactional
    public Map<String, Object> customerReply(UUID userId, UUID requestId, String message) {
        SupportRequest request = requests.findByIdAndUserId(requestId, userId).orElseThrow(SupportService::missing);
        String clean = multiLine(message, MAX_MESSAGE);
        if (clean.length() < 2) {
            throw bad("Please write your message.");
        }
        messages.save(new SupportMessage(request.getId(), userId, false, clean));
        markSeen(request.getId());
        request.setStatus(SupportRequest.OPEN); // a reply from the customer reopens a resolved request
        requests.save(request);
        String business = businesses.findById(request.getBusinessId()).map(Business::getName).orElse("");
        notifications.toTeam(request.getSubject(), business, accounts.emailOf(userId).orElse(""), clean, false);
        aiAfterCommit(request.getId());
        return detail(request);
    }

    // ---- staff side ----

    @Transactional(readOnly = true)
    public Map<String, Object> queue(String status) {
        String wanted = status == null || status.isBlank() ? null : status.toUpperCase();
        if (wanted != null && !SupportRequest.STATUSES.contains(wanted)) {
            throw bad("That filter isn't available.");
        }
        List<SupportRequest> rows = wanted == null
                ? requests.findTop200ByOrderByUpdatedAtDesc()
                : requests.findTop200ByStatusOrderByUpdatedAtDesc(wanted);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", rows.stream().map(r -> summary(r, r.getUserId())).toList());
        out.put("openCount", requests.countByStatus(SupportRequest.OPEN));
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> staffDetail(UUID requestId) {
        return detail(requests.findById(requestId).orElseThrow(SupportService::missing));
    }

    @Transactional
    public Map<String, Object> staffReply(UUID staffUserId, UUID requestId, String message) {
        SupportRequest request = requests.findById(requestId).orElseThrow(SupportService::missing);
        String clean = multiLine(message, MAX_MESSAGE);
        if (clean.length() < 2) {
            throw bad("Please write your reply.");
        }
        messages.save(new SupportMessage(request.getId(), staffUserId, true, clean));
        if (request.getAssignedTo() == null) {
            request.assignTo(staffUserId);
        }
        request.setStatus(SupportRequest.IN_PROGRESS);
        requests.save(request);
        accounts.emailOf(request.getUserId()).ifPresent(to -> notifications.toCustomer(to, request.getSubject(), clean));
        return detail(request);
    }

    @Transactional
    public Map<String, Object> staffSetStatus(UUID requestId, String status) {
        String wanted = status == null ? "" : status.toUpperCase();
        if (!SupportRequest.STATUSES.contains(wanted)) {
            throw bad("That status isn't available.");
        }
        SupportRequest request = requests.findById(requestId).orElseThrow(SupportService::missing);
        request.setStatus(wanted);
        requests.save(request);
        return detail(request);
    }

    // ---- views and helpers ----

    /** The AI assistant answers once the customer's message is safely saved. */
    private void aiAfterCommit(UUID requestId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    aiResponder.respondLater(requestId);
                }
            });
        } else {
            aiResponder.respondLater(requestId);
        }
    }

    private Map<String, Object> summary(SupportRequest r, UUID staffViewOfUser) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("subject", r.getSubject());
        m.put("status", r.getStatus());
        m.put("createdAt", r.getCreatedAt());
        m.put("updatedAt", r.getUpdatedAt());
        SupportMessage last = messages.findFirstByRequestIdOrderByCreatedAtDesc(r.getId());
        if (last != null) {
            m.put("lastFromStaff", last.isFromStaff());
        }
        if (staffViewOfUser != null) {
            m.put("businessName", businesses.findById(r.getBusinessId()).map(Business::getName).orElse(""));
            m.put("customerEmail", accounts.emailOf(staffViewOfUser).orElse(""));
        }
        return m;
    }

    private Map<String, Object> detail(SupportRequest r) {
        Map<String, Object> m = summary(r, r.getUserId());
        m.put("messages", messages.findByRequestIdOrderByCreatedAtAsc(r.getId()).stream().map(x -> {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("id", x.getId());
            v.put("fromStaff", x.isFromStaff());
            v.put("ai", x.isAi());
            v.put("body", x.getBody());
            v.put("createdAt", x.getCreatedAt());
            return v;
        }).toList());
        return m;
    }

    private static ApiException missing() {
        return ApiException.notFound("We couldn't find that support request.");
    }

    private static ApiException bad(String message) {
        return ApiException.badRequest("INVALID_SUPPORT_REQUEST", message);
    }

    static String oneLine(String value, int max) {
        if (value == null) {
            return "";
        }
        String s = value.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        return s.length() > max ? s.substring(0, max).trim() : s;
    }

    static String multiLine(String value, int max) {
        if (value == null) {
            return "";
        }
        String s = value.replace("\r\n", "\n").replace('\r', '\n')
                .replaceAll("[\\p{Cntrl}&&[^\n]]", " ").replaceAll("\n{3,}", "\n\n").trim();
        return s.length() > max ? s.substring(0, max).trim() : s;
    }
}
