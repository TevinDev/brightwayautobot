package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/**
 * Several websites on one account, with the pricing rules that keep it safe:
 * extra websites need a paid plan on the account, the free trial is one per account,
 * and each website needs its own plan to go online.
 */
@TestPropertySource(properties = "brightway.billing.max-websites-per-account=3")
class MultiWebsiteIT extends ApiTestSupport {

    private static final String BUSINESS_PLAN = "40000000-0000-0000-0000-000000000002";

    @Autowired
    JdbcTemplate jdbc;

    private String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private void pay(String businessId) {
        Instant now = Instant.now();
        jdbc.update("INSERT INTO subscriptions (id, business_id, plan_id, status, price_cents, started_at, "
                        + "current_period_start, current_period_end, source) VALUES (?, ?, ?, 'ACTIVE', 19900, ?, ?, ?, 'ADMIN')",
                UUID.randomUUID(), UUID.fromString(businessId), UUID.fromString(BUSINESS_PLAN),
                Timestamp.from(now), Timestamp.from(now), Timestamp.from(now.plus(30, ChronoUnit.DAYS)));
    }

    private Map<String, Object> addWebsite(Owner owner, String name) {
        return call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", name, "businessCategory", "RESTAURANT", "whatsappNumber", "072 555 0102")).getBody();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> addWebsiteStatus(Owner owner) {
        return (Map<String, Object>) call(HttpMethod.GET, "/api/v1/me", owner, null).getBody().get("addWebsite");
    }

    @Test
    @SuppressWarnings("unchecked")
    void extraWebsitesNeedAPaidPlan_trialIsOncePerAccount_eachWebsitePaysToGoOnline() {
        Owner owner = newOwner("First " + unique());

        // Nothing paid yet: no extra website, and /me says why
        ResponseEntity<Map> early = call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", "Too early " + unique(), "businessCategory", "SALON"));
        assertThat(status(early)).isEqualTo(402);
        assertThat(early.getBody().get("code")).isEqualTo("PAID_PLAN_REQUIRED");
        assertThat(addWebsiteStatus(owner).get("allowed")).isEqualTo(false);

        // A free trial is not a paid plan
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/billing/trial", owner, Map.of("planCode", "BUSINESS"))))
                .isEqualTo(200);
        assertThat(status(call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", "Still early " + unique(), "businessCategory", "SALON")))).isEqualTo(402);

        // Paying (the trial row becomes a paid plan) opens it up
        jdbc.update("UPDATE subscriptions SET status = 'ACTIVE', current_period_end = now() + interval '30 days' "
                + "WHERE business_id = ?", UUID.fromString(owner.businessId()));
        assertThat(addWebsiteStatus(owner).get("allowed")).isEqualTo(true);

        // Input checks and duplicate protection
        assertThat(status(call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", "  ", "businessCategory", "SALON")))).isEqualTo(400);
        assertThat(status(call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", "Bad category", "businessCategory", "SPACESHIPS")))).isEqualTo(400);

        String secondName = "Second " + unique();
        Map<String, Object> second = addWebsite(owner, secondName);
        String secondId = (String) second.get("id");
        assertThat(secondId).isNotBlank();
        ResponseEntity<Map> duplicate = call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", secondName.toUpperCase(), "businessCategory", "SALON"));
        assertThat(status(duplicate)).isEqualTo(409);
        assertThat(duplicate.getBody().get("code")).isEqualTo("NAME_IN_USE");

        // Both websites are on the account
        List<Map<String, Object>> mine = (List<Map<String, Object>>) call(HttpMethod.GET, "/api/v1/me", owner, null)
                .getBody().get("businesses");
        assertThat(mine).hasSize(2);

        // The account's one free trial is already used: the new website gets none
        Owner secondOwner = new Owner(owner.token(), owner.email(), secondId);
        assertThat(call(HttpMethod.GET, biz(secondOwner) + "/billing", secondOwner, null).getBody().get("trialAvailable"))
                .isEqualTo(false);
        assertThat(status(call(HttpMethod.POST, biz(secondOwner) + "/billing/trial", secondOwner,
                Map.of("planCode", "BUSINESS")))).isEqualTo(409);

        // The new website can be built for free, but it has no plan of its own: the first website's plan
        // does not cover it. (Going online is gated on this plan; the test setup relaxes that gate so
        // other tests can publish, so it is checked against the running app instead.)
        assertThat(status(call(HttpMethod.POST, biz(secondOwner) + "/website", secondOwner,
                Map.of("templateCode", "restaurant")))).isEqualTo(200);
        assertThat(call(HttpMethod.GET, biz(secondOwner) + "/billing", secondOwner, null).getBody().get("state"))
                .isEqualTo("NONE");
        assertThat(call(HttpMethod.GET, biz(owner) + "/billing", owner, null).getBody().get("state"))
                .isEqualTo("ACTIVE");
        pay(secondId);
        assertThat(call(HttpMethod.GET, biz(secondOwner) + "/billing", secondOwner, null).getBody().get("state"))
                .isEqualTo("ACTIVE");

        // Another account sees nothing of it
        Owner rival = newOwner("Rival " + unique());
        assertThat(status(call(HttpMethod.GET, biz(secondOwner) + "/website", rival, null))).isEqualTo(404);
        assertThat(status(call(HttpMethod.GET, biz(secondOwner) + "/billing", rival, null))).isEqualTo(404);
        assertThat((List<?>) call(HttpMethod.GET, "/api/v1/me", rival, null).getBody().get("businesses")).hasSize(1);

        // The safety ceiling (3 in this test) stops the account from running away
        assertThat(status(call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", "Third " + unique(), "businessCategory", "SALON")))).isEqualTo(200);
        ResponseEntity<Map> fourth = call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", "Fourth " + unique(), "businessCategory", "SALON"));
        assertThat(status(fourth)).isEqualTo(409);
        assertThat(fourth.getBody().get("code")).isEqualTo("TOO_MANY_WEBSITES");
        assertThat(addWebsiteStatus(owner).get("allowed")).isEqualTo(false);
    }
}
