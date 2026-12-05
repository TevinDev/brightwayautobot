package za.co.brightway.platform.admin.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The numbers shown on the staff landing page: customers, plans, revenue, websites and support tickets.
 * Read-only aggregate queries. Each role only receives the sections it may see: support staff do not see
 * revenue, finance staff do not see customer conversations.
 */
@Service
public class AdminOverviewService {

    private static final int RECENT_TICKETS = 6;
    private static final int SIGNUP_DAYS = 30;

    private final JdbcTemplate jdbc;

    public AdminOverviewService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> overview(String role) {
        boolean admin = "ADMIN".equals(role);
        boolean support = admin || "SUPPORT".equals(role);
        boolean finance = admin || "FINANCE".equals(role);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("generatedAt", Instant.now());
        out.put("customers", customers());
        if (finance) {
            out.put("plans", plans());
            out.put("revenue", revenue());
        }
        if (support) {
            out.put("websites", websites());
            out.put("tickets", tickets());
        }
        if (admin) {
            out.put("usage", usage());
        }
        return out;
    }

    private Map<String, Object> customers() {
        Map<String, Object> m = jdbc.queryForObject("""
                SELECT count(*) AS total,
                       count(*) FILTER (WHERE status = 'ACTIVE') AS verified,
                       count(*) FILTER (WHERE status = 'PENDING_VERIFICATION') AS unverified,
                       count(*) FILTER (WHERE created_at >= now() - interval '7 days') AS last7,
                       count(*) FILTER (WHERE created_at >= now() - interval '30 days') AS last30,
                       count(*) FILTER (WHERE created_at >= now() - interval '60 days'
                                          AND created_at < now() - interval '30 days') AS previous30
                FROM users WHERE role = 'CUSTOMER'""", (rs, i) -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("total", rs.getLong("total"));
            r.put("verified", rs.getLong("verified"));
            r.put("unverified", rs.getLong("unverified"));
            r.put("last7Days", rs.getLong("last7"));
            r.put("last30Days", rs.getLong("last30"));
            r.put("previous30Days", rs.getLong("previous30"));
            return r;
        });
        m.put("businesses", jdbc.queryForObject(
                "SELECT count(*) FROM businesses WHERE status <> 'CLOSED'", Long.class));
        m.put("onNoPlan", jdbc.queryForObject("""
                SELECT count(*) FROM businesses b
                WHERE b.status <> 'CLOSED'
                  AND NOT EXISTS (SELECT 1 FROM subscriptions s WHERE s.business_id = b.id
                                  AND s.status IN ('TRIAL', 'ACTIVE', 'PAST_DUE'))""", Long.class));
        // One entry per day for the last 30 days, including days with no signups.
        m.put("signupsPerDay", jdbc.query("""
                SELECT d::date AS day, count(u.id) AS n
                FROM generate_series((now() AT TIME ZONE 'UTC')::date - ?, (now() AT TIME ZONE 'UTC')::date,
                                     interval '1 day') d
                LEFT JOIN users u ON u.role = 'CUSTOMER' AND (u.created_at AT TIME ZONE 'UTC')::date = d::date
                GROUP BY d ORDER BY d""", (rs, i) -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("day", rs.getDate("day").toString());
            r.put("signups", rs.getLong("n"));
            return r;
        }, SIGNUP_DAYS - 1));
        return m;
    }

    /** How many businesses are on each plan, split into paying, trial and past due. */
    private List<Map<String, Object>> plans() {
        return jdbc.query("""
                SELECT p.code, p.name,
                       count(s.id) FILTER (WHERE s.status = 'ACTIVE') AS paying,
                       count(s.id) FILTER (WHERE s.status = 'TRIAL') AS trial,
                       count(s.id) FILTER (WHERE s.status = 'PAST_DUE') AS past_due,
                       COALESCE(sum(s.price_cents) FILTER (WHERE s.status = 'ACTIVE'), 0) AS mrr_cents
                FROM subscription_plans p
                LEFT JOIN subscriptions s ON s.plan_id = p.id AND s.status IN ('TRIAL', 'ACTIVE', 'PAST_DUE')
                GROUP BY p.id ORDER BY p.sort_order""", (rs, i) -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("code", rs.getString("code"));
            r.put("name", rs.getString("name"));
            r.put("paying", rs.getLong("paying"));
            r.put("trial", rs.getLong("trial"));
            r.put("pastDue", rs.getLong("past_due"));
            r.put("mrrCents", rs.getLong("mrr_cents"));
            return r;
        });
    }

    private Map<String, Object> revenue() {
        Map<String, Object> m = new LinkedHashMap<>();
        // Monthly recurring revenue: what paying (not trial) customers are charged each month.
        m.put("mrrCents", jdbc.queryForObject(
                "SELECT COALESCE(sum(price_cents), 0) FROM subscriptions WHERE status = 'ACTIVE'", Long.class));
        m.put("payingCustomers", jdbc.queryForObject(
                "SELECT count(*) FROM subscriptions WHERE status = 'ACTIVE'", Long.class));
        m.put("onTrial", jdbc.queryForObject(
                "SELECT count(*) FROM subscriptions WHERE status = 'TRIAL'", Long.class));
        m.put("pastDue", jdbc.queryForObject(
                "SELECT count(*) FROM subscriptions WHERE status = 'PAST_DUE'", Long.class));
        m.put("cancellingAtPeriodEnd", jdbc.queryForObject(
                "SELECT count(*) FROM subscriptions WHERE status = 'ACTIVE' AND cancel_at_period_end", Long.class));
        m.put("expiredLast30Days", jdbc.queryForObject("""
                SELECT count(*) FROM subscriptions
                WHERE status = 'EXPIRED' AND current_period_end >= now() - interval '30 days'""", Long.class));
        m.put("collectedLast30DaysCents", jdbc.queryForObject("""
                SELECT COALESCE(sum(amount_cents), 0) FROM payments
                WHERE status = 'PAID' AND paid_at >= now() - interval '30 days'""", Long.class));
        m.put("paymentsAwaitingConfirmation", jdbc.queryForObject(
                "SELECT count(*) FROM payments WHERE status = 'PENDING' AND method = 'MANUAL_EFT'", Long.class));
        return m;
    }

    private Map<String, Object> websites() {
        return jdbc.queryForObject("""
                SELECT count(*) AS total,
                       count(*) FILTER (WHERE status = 'PUBLISHED') AS published,
                       count(*) FILTER (WHERE suspended_at IS NOT NULL) AS suspended,
                       count(*) FILTER (WHERE created_at >= now() - interval '7 days') AS new7
                FROM websites""", (rs, i) -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("total", rs.getLong("total"));
            r.put("published", rs.getLong("published"));
            r.put("drafts", rs.getLong("total") - rs.getLong("published"));
            r.put("suspended", rs.getLong("suspended"));
            r.put("createdLast7Days", rs.getLong("new7"));
            return r;
        });
    }

    private Map<String, Object> tickets() {
        Map<String, Object> m = jdbc.queryForObject("""
                SELECT count(*) FILTER (WHERE status = 'OPEN') AS open,
                       count(*) FILTER (WHERE status = 'IN_PROGRESS') AS in_progress,
                       count(*) FILTER (WHERE status = 'RESOLVED' AND updated_at >= now() - interval '7 days') AS resolved7,
                       min(created_at) FILTER (WHERE status = 'OPEN') AS oldest_open
                FROM support_requests""", (rs, i) -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("open", rs.getLong("open"));
            r.put("inProgress", rs.getLong("in_progress"));
            r.put("resolvedLast7Days", rs.getLong("resolved7"));
            var oldest = rs.getTimestamp("oldest_open");
            r.put("oldestOpenSince", oldest == null ? null : oldest.toInstant());
            return r;
        });
        // A ticket "waits for us" when the last human message in it came from the customer.
        // Replies written by the AI assistant do not count as an answer.
        String waiting = """
                r.status <> 'RESOLVED' AND
                (SELECT m.from_staff FROM support_messages m
                  WHERE m.request_id = r.id AND NOT m.ai ORDER BY m.created_at DESC LIMIT 1) IS NOT TRUE""";
        m.put("waitingForUs", jdbc.queryForObject(
                "SELECT count(*) FROM support_requests r WHERE " + waiting, Long.class));
        List<Map<String, Object>> recent = new ArrayList<>(jdbc.query("""
                SELECT r.id, r.subject, r.status, r.created_at, r.updated_at, b.name AS business_name,
                       (""" + waiting + """
                       ) AS waiting
                FROM support_requests r
                JOIN businesses b ON b.id = r.business_id
                WHERE r.status <> 'RESOLVED'
                ORDER BY waiting DESC, r.updated_at DESC
                LIMIT ?""", (rs, i) -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", rs.getObject("id", UUID.class));
            r.put("subject", rs.getString("subject"));
            r.put("status", rs.getString("status"));
            r.put("businessName", rs.getString("business_name"));
            r.put("waitingForUs", rs.getBoolean("waiting"));
            r.put("createdAt", rs.getTimestamp("created_at").toInstant());
            r.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
            return r;
        }, RECENT_TICKETS));
        m.put("recent", recent);
        return m;
    }

    /** Platform activity that is not about money or tickets. */
    private Map<String, Object> usage() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("aiDraftsThisMonth", jdbc.queryForObject(
                "SELECT count(*) FROM ai_site_drafts WHERE created_at >= date_trunc('month', now())", Long.class));
        m.put("enquiriesLast7Days", jdbc.queryForObject(
                "SELECT count(*) FROM enquiries WHERE created_at >= now() - interval '7 days'", Long.class));
        return m;
    }
}
