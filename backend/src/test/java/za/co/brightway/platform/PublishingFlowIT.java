package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import za.co.brightway.platform.publishing.dns.DnsTxtVerifier;
import za.co.brightway.platform.site.service.SiteService;

/** Phase 5 integration: domains, host routing, TLS check, suspension, analytics. */
class PublishingFlowIT extends ApiTestSupport {

    @MockBean
    DnsTxtVerifier dns;

    @Autowired
    SiteService siteService;

    private String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> connect(Owner owner, String domain) {
        ResponseEntity<Map> r = call(HttpMethod.POST, biz(owner) + "/domains/connect", owner, Map.of("domain", domain));
        assertThat(status(r)).isEqualTo(200);
        return (Map<String, Object>) r.getBody();
    }

    private ResponseEntity<Map> resolve(String host) {
        return rest.getForEntity("/api/v1/public/hosts/resolve?host=" + host, Map.class);
    }

    private int tls(String domain) {
        return rest.getForEntity("/api/v1/internal/tls-allowed?domain=" + domain, Void.class).getStatusCode().value();
    }

    @Test
    void connectOwnDomain_verifyOwnership_thenRouteAndAllowCertificate() {
        Owner owner = newOwner("Danie Consulting " + unique(), "CONSULTING");
        String domain = "danie-" + unique() + ".co.za";

        // a website must exist first
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/connect", owner, Map.of("domain", domain))))
                .isEqualTo(400);
        Map<String, Object> site = createAndPublishSite(owner, "service-business");
        String subdomain = (String) site.get("subdomain");

        Map<String, Object> pending = connect(owner, "https://" + domain.toUpperCase() + "/");
        assertThat(pending.get("domain")).isEqualTo(domain);
        assertThat(pending.get("status")).isEqualTo("PENDING_VERIFICATION");
        assertThat(pending.get("statusLabel")).isEqualTo("Waiting for your domain details");
        List<Map<String, Object>> records = (List<Map<String, Object>>) pending.get("records");
        assertThat(records).hasSize(2);
        assertThat(records.get(0).get("type")).isEqualTo("TXT");
        assertThat(records.get(0).get("name")).isEqualTo("_brightway-verify." + domain);
        String txtValue = (String) records.get(0).get("value");
        assertThat(txtValue).startsWith("brightway-verify=");
        assertThat(records.get(1).get("type")).isEqualTo("CNAME");
        assertThat(pending.get("note")).isNotNull(); // apex address advice
        String domainId = (String) pending.get("id");

        // not routed and no certificate while unverified
        assertThat(status(resolve(domain))).isEqualTo(404);
        assertThat(tls(domain)).isEqualTo(404);

        // DNS has nothing yet: stays pending with a friendly message
        when(dns.txtRecords(anyString())).thenReturn(List.of());
        Map<String, Object> stillPending = call(HttpMethod.POST, biz(owner) + "/domains/" + domainId + "/verify",
                owner, null).getBody();
        assertThat(stillPending.get("status")).isEqualTo("PENDING_VERIFICATION");
        assertThat((String) stillPending.get("message")).contains("few hours");

        // the wrong value does not verify either
        when(dns.txtRecords("_brightway-verify." + domain)).thenReturn(List.of("brightway-verify=wrong"));
        assertThat(call(HttpMethod.POST, biz(owner) + "/domains/" + domainId + "/verify", owner, null)
                .getBody().get("status")).isEqualTo("PENDING_VERIFICATION");

        // the right value verifies
        when(dns.txtRecords("_brightway-verify." + domain)).thenReturn(List.of("v=spf1 -all", txtValue));
        Map<String, Object> active = call(HttpMethod.POST, biz(owner) + "/domains/" + domainId + "/verify",
                owner, null).getBody();
        assertThat(active.get("status")).isEqualTo("ACTIVE");
        assertThat(active.get("statusLabel")).isEqualTo("Connected");
        assertThat(active).doesNotContainKey("records");

        // routed and certificate allowed, including the www variant
        assertThat(resolve(domain).getBody().get("subdomain")).isEqualTo(subdomain);
        assertThat(resolve("www." + domain).getBody().get("subdomain")).isEqualTo(subdomain);
        assertThat(tls(domain)).isEqualTo(200);
        assertThat(tls("www." + domain)).isEqualTo(200);
        assertThat(tls("stranger-" + unique() + ".co.za")).isEqualTo(404);

        // a second business cannot take the same address
        Owner rival = newOwner("Rival " + unique());
        createAndPublishSite(rival, "salon-beauty");
        assertThat(status(call(HttpMethod.POST, biz(rival) + "/domains/connect", rival, Map.of("domain", domain))))
                .isEqualTo(409);

        // ...and cannot verify, list or remove someone else's domain
        assertThat(status(call(HttpMethod.POST, biz(rival) + "/domains/" + domainId + "/verify", rival, null)))
                .isEqualTo(404);
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/" + domainId + "/verify", rival, null)))
                .isEqualTo(404);
        assertThat(status(call(HttpMethod.GET, biz(owner) + "/domains", rival, null))).isEqualTo(404);

        // removing frees the name and stops routing
        assertThat(status(call(HttpMethod.DELETE, biz(owner) + "/domains/" + domainId, owner, null))).isEqualTo(200);
        assertThat(status(resolve(domain))).isEqualTo(404);
        assertThat(tls(domain)).isEqualTo(404);
        assertThat(status(call(HttpMethod.POST, biz(rival) + "/domains/connect", rival, Map.of("domain", domain))))
                .isEqualTo(200);
    }

    @Test
    void domainInputIsValidated() {
        Owner owner = newOwner("Validation " + unique());
        createAndPublishSite(owner, "salon-beauty");
        for (String bad : new String[]{"", "not a domain", "localhost", "192.168.1.1", "brightwaydigital.co.za",
                "shop.brightwaydigital.co.za"}) {
            assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/connect", owner, Map.of("domain", bad))))
                    .as("rejects '%s'", bad).isEqualTo(400);
        }
    }

    @Test
    void buyDomain_customerIsTheRegistrant_andRulesAreEnforced() {
        Owner owner = newOwner("Buyer " + unique());
        createAndPublishSite(owner, "salon-beauty");
        String domain = "buyer-" + unique() + ".co.za";

        Map<String, Object> search = call(HttpMethod.GET, biz(owner) + "/domains/search?name=" + domain, owner, null).getBody();
        assertThat(search.get("available")).isEqualTo(true);
        assertThat(search.get("testMode")).isEqualTo(true); // mock registrar is labelled
        assertThat(search.get("priceCents")).isEqualTo(11500);

        Map<String, Object> taken = call(HttpMethod.GET, biz(owner) + "/domains/search?name=taken-" + unique() + ".co.za",
                owner, null).getBody();
        assertThat(taken.get("available")).isEqualTo(false);

        Map<String, Object> request = Map.ofEntries(Map.entry("domain", domain),
                Map.entry("registrantName", "Thandi Mokoena"), Map.entry("registrantEmail", "thandi@example.co.za"),
                Map.entry("phone", "072 123 4567"), Map.entry("address", "12 Long Street"),
                Map.entry("city", "Cape Town"), Map.entry("province", "Western Cape"),
                Map.entry("postalCode", "8001"), Map.entry("acceptTerms", true));

        // terms, name, email and contact details are required: the customer is the legal registrant
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/buy", owner,
                Map.of("domain", domain, "registrantName", "Thandi", "registrantEmail", "thandi@example.co.za")))).isEqualTo(400);
        Map<String, Object> noTerms = new java.util.HashMap<>(request);
        noTerms.remove("acceptTerms");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/buy", owner, noTerms))).isEqualTo(400);
        Map<String, Object> noPhone = new java.util.HashMap<>(request);
        noPhone.put("phone", "");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/buy", owner, noPhone))).isEqualTo(400);
        Map<String, Object> blankName = new java.util.HashMap<>(request);
        blankName.put("registrantName", " ");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/buy", owner, blankName))).isEqualTo(400);
        Map<String, Object> badEmail = new java.util.HashMap<>(request);
        badEmail.put("registrantEmail", "not-an-email");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/buy", owner, badEmail))).isEqualTo(400);
        Map<String, Object> unavailable = new java.util.HashMap<>(request);
        unavailable.put("domain", "taken-" + unique() + ".co.za");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/buy", owner, unavailable))).isEqualTo(409);

        // starting a purchase reserves the name and asks for payment. Nothing is registered or routed yet.
        ResponseEntity<Map> started = call(HttpMethod.POST, biz(owner) + "/domains/buy", owner, request);
        assertThat(status(started)).isEqualTo(200);
        assertThat(started.getBody().get("status")).isEqualTo("AWAITING_PAYMENT");
        assertThat(started.getBody().get("amountCents")).isEqualTo(11500);
        String paymentId = (String) started.getBody().get("paymentId");
        assertThat(paymentId).isNotBlank();
        assertThat((String) started.getBody().get("checkoutUrl")).contains(paymentId);
        assertThat(status(resolve(domain))).isEqualTo(404);
        // tapping buy again returns the same payment, never a second charge
        assertThat(call(HttpMethod.POST, biz(owner) + "/domains/buy", owner, request).getBody().get("paymentId"))
                .isEqualTo(paymentId);
        // the name is reserved while the customer pays
        assertThat(call(HttpMethod.GET, biz(owner) + "/domains/search?name=" + domain, owner, null)
                .getBody().get("available")).isEqualTo(false);

        // a failed payment frees the name again
        rest.postForEntity("/api/v1/public/payments/test/" + paymentId, Map.of("paid", false), Map.class);
        assertThat(call(HttpMethod.GET, biz(owner) + "/domains/search?name=" + domain, owner, null)
                .getBody().get("available")).isEqualTo(true);

        // a second attempt that is paid registers the domain in the customer's name
        ResponseEntity<Map> second = call(HttpMethod.POST, biz(owner) + "/domains/buy", owner, request);
        String secondPayment = (String) second.getBody().get("paymentId");
        assertThat(secondPayment).isNotEqualTo(paymentId);
        ResponseEntity<Map> paid = rest.postForEntity("/api/v1/public/payments/test/" + secondPayment,
                Map.of("paid", true), Map.class);
        assertThat(paid.getBody().get("status")).isEqualTo("PAID");

        Map<String, Object> bought = ((List<Map<String, Object>>) call(HttpMethod.GET, biz(owner) + "/domains", owner,
                null).getBody().get("items")).get(0);
        assertThat(bought.get("origin")).isEqualTo("PURCHASED");
        assertThat(bought.get("status")).isEqualTo("ACTIVE");
        assertThat(bought.get("registrantName")).isEqualTo("Thandi Mokoena");
        assertThat(bought.get("registrantEmail")).isEqualTo("thandi@example.co.za");
        assertThat(bought.get("expiresAt")).isNotNull();

        // paid domains route immediately
        assertThat(status(resolve(domain))).isEqualTo(200);
        assertThat(tls(domain)).isEqualTo(200);

        // paying twice does nothing, buying it again fails, and it no longer shows as available
        rest.postForEntity("/api/v1/public/payments/test/" + secondPayment, Map.of("paid", true), Map.class);
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/domains/buy", owner, request))).isEqualTo(409);
        assertThat(call(HttpMethod.GET, biz(owner) + "/domains/search?name=" + domain, owner, null)
                .getBody().get("available")).isEqualTo(false);

        Map<String, Object> list = call(HttpMethod.GET, biz(owner) + "/domains", owner, null).getBody();
        assertThat((List<?>) list.get("items")).hasSize(1);
    }

    @Test
    void platformAddressesResolveAndGateCertificates() {
        Owner owner = newOwner("Address Router " + unique());
        Map<String, Object> site = createAndPublishSite(owner, "service-business");
        String sub = (String) site.get("subdomain");
        String base = "brightwaydigital.co.za";

        assertThat(resolve(sub + "." + base).getBody().get("subdomain")).isEqualTo(sub);
        assertThat(resolve((sub + "." + base).toUpperCase() + ":3000").getBody().get("subdomain")).isEqualTo(sub);
        assertThat(tls(sub + "." + base)).isEqualTo(200);

        // reserved words, nested labels and unknown sites are not served or certified
        assertThat(status(resolve("www." + base))).isEqualTo(404);
        assertThat(status(resolve("a.b." + base))).isEqualTo(404);
        assertThat(tls("no-such-site-" + unique() + "." + base)).isEqualTo(404);
        assertThat(tls(base)).isEqualTo(404);
    }

    @Test
    void suspendedSiteShowsHoldingStateAndCannotBePublished() {
        Owner owner = newOwner("Pausable " + unique());
        Map<String, Object> site = createAndPublishSite(owner, "salon-beauty");
        String sub = (String) site.get("subdomain");
        assertThat(status(rest.getForEntity("/api/v1/public/sites/" + sub, Map.class))).isEqualTo(200);

        siteService.suspendForAdmin(UUID.fromString(owner.businessId()), "Unpaid invoice");
        ResponseEntity<Map> held = rest.getForEntity("/api/v1/public/sites/" + sub, Map.class);
        assertThat(status(held)).isEqualTo(503);
        assertThat(held.getBody().get("code")).isEqualTo("SITE_SUSPENDED");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/publish", owner, null))).isEqualTo(409);
        assertThat(call(HttpMethod.GET, biz(owner) + "/website", owner, null).getBody().get("suspended")).isEqualTo(true);

        siteService.reinstateForAdmin(UUID.fromString(owner.businessId()));
        assertThat(status(rest.getForEntity("/api/v1/public/sites/" + sub, Map.class))).isEqualTo(200);
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/publish", owner, null))).isEqualTo(200);
    }

    @Test
    void analyticsShowOnlyRealCounts() {
        Owner owner = newOwner("Counted " + unique());
        Map<String, Object> site = createAndPublishSite(owner, "salon-beauty");
        String sub = (String) site.get("subdomain");
        String url = "/api/v1/public/sites/" + sub + "/visit";

        Map<String, Object> empty = call(HttpMethod.GET, biz(owner) + "/analytics?days=30", owner, null).getBody();
        assertThat(empty.get("hasData")).isEqualTo(false);
        assertThat(empty.get("totalViews")).isEqualTo(0);

        HttpHeaders human = new HttpHeaders();
        human.setContentType(MediaType.APPLICATION_JSON);
        human.set(HttpHeaders.USER_AGENT, "Mozilla/5.0 (Linux; Android 13) Chrome/120 Mobile");
        HttpHeaders bot = new HttpHeaders();
        bot.setContentType(MediaType.APPLICATION_JSON);
        bot.set(HttpHeaders.USER_AGENT, "Googlebot/2.1");

        for (int i = 0; i < 3; i++) {
            assertThat(status(rest.exchange(url, HttpMethod.POST, new HttpEntity<>(Map.of("path", "/"), human), Map.class)))
                    .isEqualTo(204);
        }
        rest.exchange(url, HttpMethod.POST, new HttpEntity<>(Map.of("path", "/"), bot), Map.class);
        rest.exchange(url, HttpMethod.POST, new HttpEntity<>(Map.of("path", "/<script>alert(1)</script>"), human), Map.class);
        // unknown site: still 204, nothing recorded
        assertThat(status(rest.exchange("/api/v1/public/sites/no-such-" + unique() + "/visit", HttpMethod.POST,
                new HttpEntity<>(Map.of("path", "/"), human), Map.class))).isEqualTo(204);

        Map<String, Object> stats = call(HttpMethod.GET, biz(owner) + "/analytics?days=30", owner, null).getBody();
        assertThat(stats.get("hasData")).isEqualTo(true);
        assertThat(stats.get("totalViews")).isEqualTo(4); // 3 human + 1 sanitised to "/", bot ignored
        List<Map<String, Object>> top = (List<Map<String, Object>>) stats.get("topPages");
        assertThat(top.get(0).get("path")).isEqualTo("/");
        assertThat(top.get(0).get("views")).isEqualTo(4);

        // another business cannot read these numbers
        Owner other = newOwner("Nosy " + unique());
        assertThat(status(call(HttpMethod.GET, biz(owner) + "/analytics", other, null))).isEqualTo(404);
    }
}
