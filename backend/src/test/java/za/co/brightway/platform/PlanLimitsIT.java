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
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import za.co.brightway.platform.shared.entitlement.EntitlementChecker;
import za.co.brightway.platform.shared.entitlement.Features;

/** What each plan allows: which website looks and colour schemes, and how many AI drafts. */
class PlanLimitsIT extends ApiTestSupport {

    private static final String STARTER = "40000000-0000-0000-0000-000000000001";
    private static final String BUSINESS = "40000000-0000-0000-0000-000000000002";
    private static final String PROFESSIONAL = "40000000-0000-0000-0000-000000000003";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntitlementChecker entitlements;

    private String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private void subscribe(String businessId, String planId, String status) {
        Instant now = Instant.now();
        jdbc.update("DELETE FROM subscriptions WHERE business_id = ?", UUID.fromString(businessId));
        jdbc.update("INSERT INTO subscriptions (id, business_id, plan_id, status, price_cents, started_at, "
                        + "current_period_start, current_period_end, source, trial_ends_at) "
                        + "VALUES (?, ?, ?, ?, 9900, ?, ?, ?, 'ADMIN', ?)",
                UUID.randomUUID(), UUID.fromString(businessId), UUID.fromString(planId), status,
                Timestamp.from(now), Timestamp.from(now), Timestamp.from(now.plus(30, ChronoUnit.DAYS)),
                "TRIAL".equals(status) ? Timestamp.from(now.plus(7, ChronoUnit.DAYS)) : null);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> previews(Owner owner) {
        return rest.exchange(biz(owner) + "/website/previews", HttpMethod.GET,
                new HttpEntity<>(owner.headers()), List.class).getBody();
    }

    @SuppressWarnings("unchecked")
    private List<String> sectionTypes(Map<String, Object> site) {
        List<Map<String, Object>> sections = (List<Map<String, Object>>) ((Map<String, Object>)
                ((List<?>) site.get("pages")).get(0)).get("sections");
        return sections.stream().map(s -> (String) s.get("type")).toList();
    }

    @Test
    @SuppressWarnings("unchecked")
    void looksAreLimitedByPlan_andSwitchingKeepsTheOwnersContent() {
        Owner owner = newOwner("Looks " + unique());

        // Starter: Essential looks only. Locked looks say which plan unlocks them.
        Map<String, Boolean> locked = new java.util.HashMap<>();
        for (Map<String, Object> p : previews(owner)) {
            locked.put((String) p.get("code"), (Boolean) p.get("locked"));
        }
        assertThat(locked.get("salon-beauty")).isFalse();
        assertThat(locked.get("restaurant")).isFalse();
        assertThat(locked.get("retail-clothing")).isTrue();
        ResponseEntity<Map> refused = call(HttpMethod.POST, biz(owner) + "/website", owner,
                Map.of("templateCode", "retail-clothing"));
        assertThat(status(refused)).isEqualTo(402);
        assertThat(refused.getBody().get("code")).isEqualTo("PLAN_REQUIRED");
        assertThat((String) refused.getBody().get("message")).contains("Business plan");

        // Build with an Essential look and write something
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website", owner, Map.of("templateCode", "salon-beauty"))))
                .isEqualTo(200);
        Map<String, Object> draft = call(HttpMethod.GET, biz(owner) + "/website", owner, null).getBody();
        List<Map<String, Object>> sections = (List<Map<String, Object>>) ((Map<String, Object>)
                ((List<?>) draft.get("pages")).get(0)).get("sections");
        String heroId = (String) sections.stream().filter(s -> "HERO".equals(s.get("type"))).findFirst().orElseThrow().get("id");
        assertThat(status(call(HttpMethod.PUT, biz(owner) + "/website/sections/" + heroId, owner,
                Map.of("content", Map.of("headline", "Braids that last"))))).isEqualTo(200);

        // Switching to another Essential look keeps the words; the section it doesn't have is hidden, not lost
        Map<String, Object> switched = call(HttpMethod.POST, biz(owner) + "/website/template", owner,
                Map.of("templateCode", "restaurant")).getBody();
        assertThat(((Map<String, Object>) switched.get("template")).get("code")).isEqualTo("restaurant");
        List<Map<String, Object>> after = (List<Map<String, Object>>) ((Map<String, Object>)
                ((List<?>) switched.get("pages")).get(0)).get("sections");
        assertThat(after.stream().filter(s -> "HERO".equals(s.get("type"))).findFirst().orElseThrow().get("content").toString())
                .contains("Braids that last");
        Map<String, Object> hiddenExtra = after.stream().filter(s -> "WHATSAPP_CTA".equals(s.get("type"))).findFirst().orElseThrow();
        assertThat(hiddenExtra.get("visible")).isEqualTo(false);
        assertThat(after.get(after.size() - 1).get("type")).isEqualTo("WHATSAPP_CTA");

        // Starter cannot switch to a Plus look
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/template", owner,
                Map.of("templateCode", "retail-clothing")))).isEqualTo(402);

        // Business plan: Plus looks open up
        subscribe(owner.businessId(), BUSINESS, "ACTIVE");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/template", owner,
                Map.of("templateCode", "retail-clothing")))).isEqualTo(200);
        Map<String, Object> design = (Map<String, Object>) call(HttpMethod.GET, biz(owner) + "/website", owner, null)
                .getBody().get("design");
        assertThat(design.get("tier")).isEqualTo("PLUS");
        assertThat(design.get("allowed")).isEqualTo(true);
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/publish", owner, null))).isEqualTo(200);

        // Plan drops: the live site stays, but new changes can't be published until the look or plan changes
        subscribe(owner.businessId(), STARTER, "ACTIVE");
        assertThat(((Map<String, Object>) call(HttpMethod.GET, biz(owner) + "/website", owner, null).getBody().get("design"))
                .get("allowed")).isEqualTo(false);
        assertThat(rest.getForEntity("/api/v1/public/sites/"
                + call(HttpMethod.GET, biz(owner) + "/website", owner, null).getBody().get("subdomain"), Map.class)
                .getStatusCode().value()).isEqualTo(200);
        ResponseEntity<Map> blocked = call(HttpMethod.POST, biz(owner) + "/website/publish", owner, null);
        assertThat(status(blocked)).isEqualTo(402);
        assertThat((String) blocked.getBody().get("message")).contains("switch to a look included in yours");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/template", owner,
                Map.of("templateCode", "salon-beauty")))).isEqualTo(200);
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/publish", owner, null))).isEqualTo(200);

        // Another account can't switch this website's look
        Owner rival = newOwner("Rival " + unique());
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/template", rival,
                Map.of("templateCode", "restaurant")))).isEqualTo(404);
    }

    @Test
    @SuppressWarnings("unchecked")
    void premiumLooksNeedTheProfessionalPlan_andReviewsAreAnExtraSection() {
        Owner owner = newOwner("Premium " + unique());
        subscribe(owner.businessId(), BUSINESS, "ACTIVE");

        // Business plan: Plus looks yes, Premium looks no
        Map<String, Boolean> locked = new java.util.HashMap<>();
        for (Map<String, Object> p : previews(owner)) {
            locked.put((String) p.get("code"), (Boolean) p.get("locked"));
        }
        assertThat(locked).hasSize(9);
        assertThat(locked.get("professional-services")).isFalse();
        assertThat(locked.get("studio-showcase")).isTrue();
        assertThat(locked.get("boutique-luxe")).isTrue();
        assertThat(locked.get("impact-agency")).isTrue();
        ResponseEntity<Map> refused = call(HttpMethod.POST, biz(owner) + "/website", owner,
                Map.of("templateCode", "studio-showcase"));
        assertThat(status(refused)).isEqualTo(402);
        assertThat((String) refused.getBody().get("message")).contains("Professional plan");

        // Professional plan: every look
        subscribe(owner.businessId(), PROFESSIONAL, "ACTIVE");
        for (Map<String, Object> p : previews(owner)) {
            assertThat(p.get("locked")).as((String) p.get("code")).isEqualTo(false);
        }
        Map<String, Object> created = call(HttpMethod.POST, biz(owner) + "/website", owner,
                Map.of("templateCode", "studio-showcase")).getBody();
        assertThat(sectionTypes(created)).contains("HERO", "GALLERY", "TESTIMONIALS", "FAQ", "CONTACT");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/publish", owner, null))).isEqualTo(200);

        // Reviews and questions are an extra section: this plan includes extras, so they appear on the live site
        String subdomain = (String) created.get("subdomain");
        Map<String, Object> live = rest.getForEntity("/api/v1/public/sites/" + subdomain, Map.class).getBody();
        assertThat(sectionTypes(live)).contains("TESTIMONIALS", "FAQ");
    }

    @Test
    @SuppressWarnings("unchecked")
    void colourSchemes_starterGetsTheSuggestedOnes_paidPlansGetAll() {
        Owner owner = newOwner("Colours " + unique(), "SALON");
        List<Map<String, Object>> starterKit = (List<Map<String, Object>>) call(HttpMethod.GET,
                biz(owner) + "/brand-starter", owner, null).getBody().get("palettes");
        List<String> starterIds = starterKit.stream().map(p -> (String) p.get("id")).toList();
        assertThat(starterIds).contains("rose-blush").doesNotContain("fresh-mint");

        ResponseEntity<Map> refused = call(HttpMethod.PUT, biz(owner) + "/brand/look", owner,
                Map.of("paletteId", "fresh-mint", "fontId", "modern-sans"));
        assertThat(status(refused)).isEqualTo(402);

        subscribe(owner.businessId(), BUSINESS, "ACTIVE");
        List<Map<String, Object>> paidKit = (List<Map<String, Object>>) call(HttpMethod.GET,
                biz(owner) + "/brand-starter", owner, null).getBody().get("palettes");
        assertThat(paidKit).hasSize(12);
    }

    @Test
    void aiDraftAllowance_followsThePlan_andIsCappedForTrialsAndNoPlan() {
        Owner owner = newOwner("Allowance " + unique());
        UUID id = UUID.fromString(owner.businessId());

        // No paid plan yet: a small taster only
        assertThat(entitlements.limit(id, Features.AI_DRAFTS)).isEqualTo(3);

        // A free trial of a big plan is still capped
        subscribe(owner.businessId(), PROFESSIONAL, "TRIAL");
        assertThat(entitlements.limit(id, Features.AI_DRAFTS)).isEqualTo(3);

        // Paid plans get their own allowance, sized below the plan price
        subscribe(owner.businessId(), STARTER, "ACTIVE");
        assertThat(entitlements.limit(id, Features.AI_DRAFTS)).isEqualTo(3);
        subscribe(owner.businessId(), BUSINESS, "ACTIVE");
        assertThat(entitlements.limit(id, Features.AI_DRAFTS)).isEqualTo(15);
        subscribe(owner.businessId(), PROFESSIONAL, "ACTIVE");
        assertThat(entitlements.limit(id, Features.AI_DRAFTS)).isEqualTo(30);
        subscribe(owner.businessId(), "40000000-0000-0000-0000-000000000004", "ACTIVE");
        assertThat(entitlements.limit(id, Features.AI_DRAFTS)).isEqualTo(50);
    }
}
