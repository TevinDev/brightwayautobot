package za.co.brightway.platform.publishing.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.site.service.SiteLookup;
import za.co.brightway.platform.tenancy.service.TenantAccess;

/**
 * Page-view counts only: per website, day and page. No IP addresses, cookies or visitor
 * identifiers are stored. Dashboards show these numbers only when real rows exist.
 */
@Service
public class AnalyticsService {

    private static final ZoneId ZONE = ZoneId.of("Africa/Johannesburg");
    private static final Pattern SAFE_PATH = Pattern.compile("^/[A-Za-z0-9/_.\\-]{0,199}$");
    private static final Pattern BOT = Pattern.compile("bot|crawl|spider|slurp|headless|preview|monitor|curl|wget",
            Pattern.CASE_INSENSITIVE);

    private final JdbcTemplate jdbc;
    private final SiteLookup sites;
    private final TenantAccess tenantAccess;

    public AnalyticsService(JdbcTemplate jdbc, SiteLookup sites, TenantAccess tenantAccess) {
        this.jdbc = jdbc;
        this.sites = sites;
        this.tenantAccess = tenantAccess;
    }

    /** Records one page view. Silently ignores unknown, unpublished, suspended sites and obvious bots. */
    @Transactional
    public void recordVisit(String subdomain, String path, String userAgent) {
        if (userAgent == null || userAgent.isBlank() || BOT.matcher(userAgent).find()) {
            return;
        }
        sites.bySubdomain(subdomain == null ? "" : subdomain.toLowerCase(Locale.ROOT))
                .filter(s -> s.published() && !s.suspended())
                .ifPresent(site -> jdbc.update(
                        "INSERT INTO website_analytics (id, website_id, day, path, views) VALUES (?, ?, ?, ?, 1) "
                                + "ON CONFLICT (website_id, day, path) DO UPDATE SET views = website_analytics.views + 1",
                        UUID.randomUUID(), site.websiteId(), LocalDate.now(ZONE), cleanPath(path)));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats(UUID businessId, int days) {
        tenantAccess.requireBusiness(businessId, false);
        int window = Math.max(1, Math.min(days, 365));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", window);
        var site = sites.byBusinessId(businessId);
        if (site.isEmpty()) {
            return empty(out);
        }
        LocalDate from = LocalDate.now(ZONE).minusDays(window - 1L);
        List<Map<String, Object>> daily = jdbc.query(
                "SELECT day, SUM(views) AS v FROM website_analytics WHERE website_id = ? AND day >= ? "
                        + "GROUP BY day ORDER BY day",
                (rs, i) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("day", rs.getDate("day").toLocalDate().toString());
                    row.put("views", rs.getLong("v"));
                    return row;
                }, site.get().websiteId(), from);
        if (daily.isEmpty()) {
            return empty(out);
        }
        List<Map<String, Object>> top = jdbc.query(
                "SELECT path, SUM(views) AS v FROM website_analytics WHERE website_id = ? AND day >= ? "
                        + "GROUP BY path ORDER BY v DESC, path LIMIT 5",
                (rs, i) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("path", rs.getString("path"));
                    row.put("views", rs.getLong("v"));
                    return row;
                }, site.get().websiteId(), from);
        long total = daily.stream().mapToLong(r -> (Long) r.get("views")).sum();
        out.put("hasData", true);
        out.put("totalViews", total);
        out.put("daily", daily);
        out.put("topPages", top);
        return out;
    }

    private static Map<String, Object> empty(Map<String, Object> out) {
        out.put("hasData", false);
        out.put("totalViews", 0L);
        out.put("daily", List.of());
        out.put("topPages", List.of());
        return out;
    }

    static String cleanPath(String path) {
        return path != null && SAFE_PATH.matcher(path).matches() ? path : "/";
    }
}
