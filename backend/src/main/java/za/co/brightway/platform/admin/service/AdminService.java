package za.co.brightway.platform.admin.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;
import za.co.brightway.platform.billing.service.BillingService;
import za.co.brightway.platform.shared.audit.AuditLog;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.shared.flags.FeatureFlags;
import za.co.brightway.platform.shared.mail.MailPort;
import za.co.brightway.platform.site.service.SiteService;

/**
 * Staff operations. Callers are already restricted to the right staff role by the controller. Every change
 * writes an audit row in the same transaction. Reads use plain queries so this module does not reach into the
 * internals of identity, tenancy or billing.
 */
@Service
public class AdminService {

    private static final Logger log = LoggerFactory.getLogger(AdminService.class);
    private static final Set<String> PAYMENT_STATUSES = Set.of("PENDING", "PAID", "FAILED", "REFUNDED");
    private static final int MAX_REASON = 255;

    /** Who is acting, for the audit trail. */
    public record Actor(UUID userId, String role, String ip) {
    }

    private final JdbcTemplate jdbc;
    private final SiteService sites;
    private final FeatureFlags flags;
    private final AuditLog audit;
    private final MailPort mail;
    private final BillingService billing;

    public AdminService(JdbcTemplate jdbc, SiteService sites, FeatureFlags flags, AuditLog audit, MailPort mail,
                        BillingService billing) {
        this.billing = billing;
        this.jdbc = jdbc;
        this.sites = sites;
        this.flags = flags;
        this.audit = audit;
        this.mail = mail;
    }

    // ---- customers ----

    @Transactional(readOnly = true)
    public List<Map<String, Object>> searchCustomers(String q) {
        String term = q == null ? "" : q.trim().toLowerCase();
        if (term.length() > 100) {
            term = term.substring(0, 100);
        }
        String like = "%" + term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return jdbc.query("""
                SELECT u.id AS user_id, u.email, u.full_name, u.phone, u.status AS user_status, u.created_at,
                       b.id AS business_id, b.name AS business_name,
                       w.subdomain, w.status AS website_status, w.suspended_at, w.suspended_reason,
                       (SELECT s.status FROM subscriptions s WHERE s.business_id = b.id
                         ORDER BY s.created_at DESC LIMIT 1) AS plan_status
                FROM users u
                LEFT JOIN business_members m ON m.user_id = u.id AND m.role = 'OWNER'
                LEFT JOIN businesses b ON b.id = m.business_id
                LEFT JOIN websites w ON w.business_id = b.id
                WHERE u.role = 'CUSTOMER'
                  AND (? = '%%' OR lower(u.email) LIKE ? ESCAPE '\\' OR lower(u.full_name) LIKE ? ESCAPE '\\'
                       OR u.phone LIKE ? ESCAPE '\\' OR lower(b.name) LIKE ? ESCAPE '\\'
                       OR lower(w.subdomain) LIKE ? ESCAPE '\\')
                ORDER BY u.created_at DESC LIMIT 50""", (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("userId", rs.getObject("user_id", UUID.class));
            m.put("email", rs.getString("email"));
            m.put("fullName", rs.getString("full_name"));
            m.put("phone", rs.getString("phone"));
            m.put("userStatus", rs.getString("user_status"));
            m.put("joinedAt", rs.getTimestamp("created_at").toInstant());
            m.put("businessId", rs.getObject("business_id", UUID.class));
            m.put("businessName", rs.getString("business_name"));
            m.put("subdomain", rs.getString("subdomain"));
            m.put("websiteStatus", rs.getString("website_status"));
            m.put("suspended", rs.getTimestamp("suspended_at") != null);
            m.put("suspendedReason", rs.getString("suspended_reason"));
            m.put("planStatus", rs.getString("plan_status"));
            return m;
        }, like, like, like, like, like, like);
    }

    @Transactional
    public Map<String, Object> suspend(Actor actor, UUID businessId, String reason) {
        String why = reason == null ? "" : reason.replaceAll("\\p{Cntrl}", " ").trim();
        if (why.isEmpty()) {
            throw ApiException.badRequest("REASON_REQUIRED", "Please give a reason. It is saved in the audit log.");
        }
        if (why.length() > MAX_REASON) {
            why = why.substring(0, MAX_REASON);
        }
        sites.suspendForAdmin(businessId, why);
        audit.record(actor.userId(), actor.role(), "WEBSITE_SUSPENDED", "business", businessId.toString(),
                Map.of("reason", why), actor.ip());
        notifyOwner(businessId, "Your website has been paused",
                "<p>Your website has been paused by the Brightway team.</p><p>Reason: " + HtmlUtils.htmlEscape(why)
                        + "</p><p>Nothing has been deleted. Please contact us through the Support page so we can sort this out.</p>");
        return Map.of("businessId", businessId, "suspended", true);
    }

    @Transactional
    public Map<String, Object> reinstate(Actor actor, UUID businessId) {
        sites.reinstateForAdmin(businessId);
        audit.record(actor.userId(), actor.role(), "WEBSITE_REINSTATED", "business", businessId.toString(),
                Map.of(), actor.ip());
        notifyOwner(businessId, "Your website is back online",
                "<p>Your website has been switched back on by the Brightway team and visitors can see it again.</p>");
        return Map.of("businessId", businessId, "suspended", false);
    }

    // ---- payments ----

    @Transactional(readOnly = true)
    public List<Map<String, Object>> payments(String status) {
        return payments(status, null);
    }

    /**
     * Payments, newest first. {@code reference} finds a customer's payments from the reference on a bank
     * statement line (for example "BW-K7M2QX9P"). Spaces and case do not matter.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> payments(String status, String reference) {
        String wanted = status == null || status.isBlank() ? null : status.toUpperCase();
        if (wanted != null && !PAYMENT_STATUSES.contains(wanted)) {
            throw ApiException.badRequest("INVALID_FILTER", "That filter isn't available.");
        }
        String ref = reference == null ? "" : reference.replaceAll("\\s", "").toUpperCase();
        if (ref.length() > 20) {
            throw ApiException.badRequest("INVALID_FILTER", "That reference is too long.");
        }
        List<Object> args = new java.util.ArrayList<>();
        List<String> where = new java.util.ArrayList<>();
        if (wanted != null) {
            where.add("p.status = ?");
            args.add(wanted);
        }
        if (!ref.isEmpty()) {
            where.add("COALESCE(p.customer_reference, p.provider_ref) = ?");
            args.add(ref);
        }
        String sql = """
                SELECT p.id, p.created_at, p.paid_at, b.id AS business_id, b.name AS business_name, p.purpose,
                       p.amount_cents, p.currency, p.method, p.provider, p.status, p.description, p.failure_reason,
                       COALESCE(p.customer_reference, p.provider_ref) AS reference, u.email AS customer_email
                FROM payments p JOIN businesses b ON b.id = p.business_id
                LEFT JOIN users u ON u.id = b.owner_user_id
                """ + (where.isEmpty() ? "" : "WHERE " + String.join(" AND ", where) + " ")
                + "ORDER BY p.created_at DESC LIMIT 100";
        org.springframework.jdbc.core.RowMapper<Map<String, Object>> row = (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rs.getObject("id", UUID.class));
            m.put("createdAt", rs.getTimestamp("created_at").toInstant());
            m.put("paidAt", rs.getTimestamp("paid_at") == null ? null : rs.getTimestamp("paid_at").toInstant());
            m.put("businessId", rs.getObject("business_id", UUID.class));
            m.put("businessName", rs.getString("business_name"));
            m.put("purpose", rs.getString("purpose"));
            m.put("amountCents", rs.getLong("amount_cents"));
            m.put("currency", rs.getString("currency"));
            m.put("method", rs.getString("method"));
            m.put("provider", rs.getString("provider"));
            m.put("reference", rs.getString("reference"));
            m.put("customerEmail", rs.getString("customer_email"));
            m.put("status", rs.getString("status"));
            m.put("description", rs.getString("description"));
            m.put("failureReason", rs.getString("failure_reason"));
            return m;
        };
        return jdbc.query(sql, row, args.toArray());
    }

    /** Marks a bank transfer as received. Activates the plan it paid for. Recorded in the audit trail. */
    @Transactional
    public Map<String, Object> confirmPayment(Actor actor, UUID paymentId) {
        Map<String, Object> result = billing.confirmManualPayment(paymentId, actor.userId());
        audit.record(actor.userId(), actor.role(), "PAYMENT_CONFIRMED", "payment", paymentId.toString(),
                Map.of("method", "MANUAL_EFT"), actor.ip());
        return result;
    }

    // ---- settings and audit ----

    @Transactional(readOnly = true)
    public List<Map<String, Object>> flags() {
        return flags.all();
    }

    @Transactional
    public Map<String, Object> setFlag(Actor actor, String key, boolean enabled) {
        boolean before = flags.set(key, enabled);
        audit.record(actor.userId(), actor.role(), "FLAG_CHANGED", "flag", key,
                Map.of("from", before, "to", enabled), actor.ip());
        return Map.of("key", key, "enabled", enabled);
    }

    public List<Map<String, Object>> auditTrail(int limit) {
        return audit.recent(limit);
    }

    public AuditLog.Verification verifyAudit() {
        return audit.verify();
    }

    private void notifyOwner(UUID businessId, String subject, String html) {
        try {
            List<String> emails = jdbc.queryForList(
                    "SELECT u.email FROM business_members m JOIN users u ON u.id = m.user_id "
                            + "WHERE m.business_id = ? AND m.role = 'OWNER'", String.class, businessId);
            emails.forEach(e -> mail.send(e, subject, html));
        } catch (RuntimeException e) {
            log.warn("Could not email the owner of {}", businessId, e);
        }
    }
}
