package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

class AdminFlowIT extends ApiTestSupport {

    @Autowired
    JdbcTemplate jdbc;

    /** Staff accounts are created by bootstrap in production. Here a registered user is promoted directly. */
    private Owner staff(String role) {
        Owner o = newOwner("Staff Co " + role);
        jdbc.update("UPDATE users SET role = ? WHERE lower(email) = lower(?)", role, o.email());
        return o;
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void customersCannotUseTheAdminApi() {
        Owner customer = newOwner("Plain Customer");
        assertThat(status(call(HttpMethod.GET, "/api/v1/admin/customers", customer, null))).isEqualTo(403);
        assertThat(status(call(HttpMethod.GET, "/api/v1/admin/audit", customer, null))).isEqualTo(403);
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/businesses/" + customer.businessId() + "/suspend",
                customer, Map.of("reason", "x")))).isEqualTo(403);
        assertThat(status(call(HttpMethod.GET, "/api/v1/admin/customers", null, null))).isEqualTo(401);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void supportCanFindAndPauseAWebsiteAndEveryChangeIsAudited() {
        String tag = "P" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Owner support = staff("SUPPORT");
        Owner customer = newOwner("Pausable " + tag);
        String sub = (String) createAndPublishSite(customer, "service-business").get("subdomain");

        List<Map<String, Object>> found = (List<Map<String, Object>>) (List) rest.exchange(
                "/api/v1/admin/customers?q=pausable " + tag.toLowerCase(), HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(support.headers()), List.class).getBody();
        assertThat(found).hasSize(1);
        assertThat(found.get(0).get("businessName")).isEqualTo("Pausable " + tag);
        assertThat(found.get(0).get("suspended")).isEqualTo(false);
        // A "%" in the search is text, not a wildcard.
        List<?> wild = rest.exchange("/api/v1/admin/customers?q=%25", HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(support.headers()), List.class).getBody();
        assertThat(wild).isEmpty();

        String base = "/api/v1/admin/businesses/" + customer.businessId();
        assertThat(status(call(HttpMethod.POST, base + "/suspend", support, Map.of("reason", " ")))).isEqualTo(400);
        assertThat(status(call(HttpMethod.POST, base + "/suspend", support,
                Map.of("reason", "Reported for abuse <b>x</b>")))).isEqualTo(200);
        verify(mail, atLeastOnce()).send(eq(customer.email()), eq("Your website has been paused"),
                contains("&lt;b&gt;x&lt;/b&gt;"));
        assertThat(status(rest.getForEntity("/api/v1/public/sites/" + sub, Map.class))).isEqualTo(503);

        assertThat(status(call(HttpMethod.POST, base + "/reinstate", support, null))).isEqualTo(200);
        assertThat(status(rest.getForEntity("/api/v1/public/sites/" + sub, Map.class))).isEqualTo(200);

        // Support can't see payments, settings or the audit log.
        assertThat(status(call(HttpMethod.GET, "/api/v1/admin/payments", support, null))).isEqualTo(403);
        assertThat(status(call(HttpMethod.GET, "/api/v1/admin/flags", support, null))).isEqualTo(403);
        assertThat(status(call(HttpMethod.GET, "/api/v1/admin/audit", support, null))).isEqualTo(403);

        Integer rows = jdbc.queryForObject(
                "SELECT count(*) FROM audit_logs WHERE target_id = ? AND action IN ('WEBSITE_SUSPENDED','WEBSITE_REINSTATED')",
                Integer.class, customer.businessId());
        assertThat(rows).isEqualTo(2);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void adminChangesSettingsAndTheAuditChainStaysIntact() {
        Owner admin = staff("ADMIN");
        Owner finance = staff("FINANCE");

        assertThat(rest.exchange("/api/v1/admin/payments", HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(finance.headers()), List.class).getStatusCode().value())
                .isEqualTo(200);
        assertThat(status(call(HttpMethod.GET, "/api/v1/admin/payments?status=BOGUS", finance, null))).isEqualTo(400);
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/flags/signups_open", finance,
                Map.of("enabled", true)))).isEqualTo(403);

        // Flip a flag and put it back.
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/flags/seo_settings", admin, Map.of("enabled", true))))
                .isEqualTo(200);
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/flags/seo_settings", admin, Map.of("enabled", false))))
                .isEqualTo(200);
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/flags/nope", admin, Map.of("enabled", true))))
                .isEqualTo(404);
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/flags/seo_settings", admin, Map.of()))).isEqualTo(400);

        Map<String, Object> check = call(HttpMethod.GET, "/api/v1/admin/audit/verify", admin, null).getBody();
        assertThat(check.get("intact")).isEqualTo(true);
        assertThat(((Number) check.get("rowsChecked")).intValue()).isGreaterThanOrEqualTo(2);

        // The database refuses to edit or delete history.
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class,
                () -> jdbc.update("UPDATE audit_logs SET action = 'TAMPERED'"));
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> jdbc.update("DELETE FROM audit_logs"));
    }
}
