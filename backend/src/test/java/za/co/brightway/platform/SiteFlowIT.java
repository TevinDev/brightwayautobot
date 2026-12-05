package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import za.co.brightway.platform.shared.mail.MailPort;

/** Phase 4 integration: website drafts, publishing, public snapshots, images, addresses, isolation. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.flyway.clean-disabled=true"})
class SiteFlowIT {

    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Autowired
    TestRestTemplate rest;

    @MockBean
    MailPort mail;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:postgresql://localhost:5433/brightway_it");
        registry.add("brightway.billing.unsubscribed-plan", () -> "STARTER"); // these tests publish without a trial
        registry.add("spring.datasource.username", () -> "brightway");
        registry.add("spring.datasource.password", () -> "brightway");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("brightway.security.jwt-secret", () -> "integration-test-secret-key-32-bytes-ok!");
        registry.add("brightway.storage.root", () -> "./target/test-storage-site-" + UUID.randomUUID());
    }

    /** Owner session: bearer token plus business id. */
    record Owner(String token, String businessId) {
        HttpHeaders headers() {
            HttpHeaders h = new HttpHeaders();
            h.setBearerAuth(token);
            h.setContentType(MediaType.APPLICATION_JSON);
            return h;
        }
    }

    private Owner newOwner(String businessName) {
        String email = "site-" + UUID.randomUUID() + "@example.co.za";
        HttpHeaders json = new HttpHeaders();
        json.setContentType(MediaType.APPLICATION_JSON);
        rest.postForEntity("/api/v1/auth/register", new HttpEntity<>(Map.of(
                "email", email, "phone", "072 123 4567", "fullName", "Owner",
                "password", "correct-horse-battery", "businessName", businessName,
                "businessCategory", "SALON", "acceptTerms", true), json), Map.class);

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mail, atLeastOnce()).send(anyString(), anyString(), body.capture());
        Matcher m = TOKEN.matcher(body.getAllValues().get(body.getAllValues().size() - 1));
        assertThat(m.find()).isTrue();
        rest.postForEntity("/api/v1/auth/verify-email", new HttpEntity<>(Map.of("token", m.group(1)), json), Map.class);

        Map<?, ?> login = rest.postForEntity("/api/v1/auth/login",
                new HttpEntity<>(Map.of("email", email, "password", "correct-horse-battery"), json), Map.class).getBody();
        String token = (String) login.get("accessToken");
        HttpHeaders auth = new HttpHeaders();
        auth.setBearerAuth(token);
        Map<?, ?> me = rest.exchange("/api/v1/me", HttpMethod.GET, new HttpEntity<>(auth), Map.class).getBody();
        String businessId = (String) ((Map<?, ?>) ((List<?>) me.get("businesses")).get(0)).get("id");
        return new Owner(token, businessId);
    }

    private ResponseEntity<Map> call(HttpMethod method, String url, Owner who, Object body) {
        return rest.exchange(url, method, new HttpEntity<>(body, who.headers()), Map.class);
    }

    private String base(Owner who) {
        return "/api/v1/businesses/" + who.businessId() + "/website";
    }

    private Map<String, Object> createSite(Owner who, String template) {
        ResponseEntity<Map> created = call(HttpMethod.POST, base(who), who, Map.of("templateCode", template));
        assertThat(created.getStatusCode().value()).isEqualTo(200);
        return (Map<String, Object>) created.getBody();
    }

    private static Map<String, Object> sectionOfType(Map<String, Object> view, String type) {
        List<Map<String, Object>> sections = sections(view);
        return sections.stream().filter(s -> type.equals(s.get("type"))).findFirst().orElseThrow();
    }

    private static List<Map<String, Object>> sections(Map<String, Object> view) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object page : (List<?>) view.get("pages")) {
            for (Object section : (List<?>) ((Map<?, ?>) page).get("sections")) {
                out.add((Map<String, Object>) section);
            }
        }
        return out;
    }

    private String uploadPng(Owner who) {
        HttpHeaders multipart = new HttpHeaders();
        multipart.setBearerAuth(who.token());
        multipart.setContentType(MediaType.MULTIPART_FORM_DATA);
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(MediaType.IMAGE_PNG);
        parts.add("file", new HttpEntity<>(new ByteArrayResource(png) {
            @Override
            public String getFilename() {
                return "photo.png";
            }
        }, fileHeaders));
        ResponseEntity<Map> resp = rest.exchange("/api/v1/businesses/" + who.businessId() + "/assets",
                HttpMethod.POST, new HttpEntity<>(parts, multipart), Map.class);
        assertThat(resp.getStatusCode().value()).isEqualTo(200);
        return (String) resp.getBody().get("assetId");
    }

    @Test
    void draftPublishAndPublicSnapshotLifecycle() {
        Owner owner = newOwner("Lerato Hair Studio");
        Map<String, Object> draft = createSite(owner, "salon-beauty");
        assertThat(draft.get("status")).isEqualTo("DRAFT");
        assertThat(sections(draft)).hasSize(8);
        assertThat(draft.get("hasUnpublishedChanges")).isEqualTo(true);
        String subdomain = (String) draft.get("subdomain");
        assertThat(subdomain).startsWith("lerato-hair-studio");

        // second website for the same business is refused
        assertThat(call(HttpMethod.POST, base(owner), owner, Map.of("templateCode", "restaurant"))
                .getStatusCode().value()).isEqualTo(409);

        // public site is invisible until published
        assertThat(rest.getForEntity("/api/v1/public/sites/" + subdomain, Map.class).getStatusCode().value())
                .isEqualTo(404);

        // editing the hero: text is stored as plain text, bad input is rejected
        String heroId = (String) sectionOfType(draft, "HERO").get("id");
        ResponseEntity<Map> edited = call(HttpMethod.PUT, base(owner) + "/sections/" + heroId, owner,
                Map.of("content", Map.of("headline", "Braids that last <script>x</script>",
                        "subheadline", "Book today", "ctaLabel", "Book on WhatsApp")));
        assertThat(edited.getStatusCode().value()).isEqualTo(200);
        assertThat(edited.getBody().get("type")).isEqualTo("HERO");
        assertThat(((Map<?, ?>) edited.getBody().get("content")).get("headline"))
                .isEqualTo("Braids that last <script>x</script>");

        ResponseEntity<Map> emptyHeadline = call(HttpMethod.PUT, base(owner) + "/sections/" + heroId, owner,
                Map.of("content", Map.of("headline", "   ")));
        assertThat(emptyHeadline.getStatusCode().value()).isEqualTo(400);

        // hide the WhatsApp section, move the hero down, then publish
        String ctaId = (String) sectionOfType(draft, "WHATSAPP_CTA").get("id");
        assertThat(call(HttpMethod.PUT, base(owner) + "/sections/" + ctaId, owner,
                Map.of("visible", false)).getStatusCode().value()).isEqualTo(200);
        ResponseEntity<Map> moved = call(HttpMethod.POST, base(owner) + "/sections/" + heroId + "/move", owner,
                Map.of("direction", "DOWN"));
        assertThat(moved.getStatusCode().value()).isEqualTo(200);
        Map<String, Object> movedView = (Map<String, Object>) moved.getBody();
        assertThat(sections(movedView).get(1).get("type")).isEqualTo("HERO");

        ResponseEntity<Map> published = call(HttpMethod.POST, base(owner) + "/publish", owner, null);
        assertThat(published.getStatusCode().value()).isEqualTo(200);
        assertThat(published.getBody().get("publishedVersion")).isEqualTo(1);

        Map<String, Object> snapshot = rest.getForEntity("/api/v1/public/sites/" + subdomain, Map.class).getBody();
        // 8 template sections, minus the hidden WhatsApp section, minus the gallery: unsubscribed businesses
        // get the Starter plan, which has no extra sections (they stay in the draft for after an upgrade).
        assertThat(sections(snapshot)).hasSize(6);
        assertThat(sections(snapshot)).noneMatch(s -> "WHATSAPP_CTA".equals(s.get("type")));
        assertThat(sections(snapshot)).noneMatch(s -> "GALLERY".equals(s.get("type")));
        assertThat(((Map<?, ?>) sectionOfType(snapshot, "HERO").get("content")).get("headline"))
                .isEqualTo("Braids that last <script>x</script>");

        // unpublished edits do not reach the live site until the next publish
        call(HttpMethod.PUT, base(owner) + "/sections/" + heroId, owner,
                Map.of("content", Map.of("headline", "New headline")));
        Map<String, Object> stillOld = rest.getForEntity("/api/v1/public/sites/" + subdomain, Map.class).getBody();
        assertThat(((Map<?, ?>) sectionOfType(stillOld, "HERO").get("content")).get("headline"))
                .isEqualTo("Braids that last <script>x</script>");
        assertThat(call(HttpMethod.GET, base(owner), owner, null).getBody().get("hasUnpublishedChanges"))
                .isEqualTo(true);

        assertThat(call(HttpMethod.POST, base(owner) + "/publish", owner, null).getBody().get("publishedVersion"))
                .isEqualTo(2);
        Map<String, Object> fresh = rest.getForEntity("/api/v1/public/sites/" + subdomain, Map.class).getBody();
        assertThat(((Map<?, ?>) sectionOfType(fresh, "HERO").get("content")).get("headline")).isEqualTo("New headline");

        // unpublishing takes the live site down
        call(HttpMethod.POST, base(owner) + "/unpublish", owner, null);
        assertThat(rest.getForEntity("/api/v1/public/sites/" + subdomain, Map.class).getStatusCode().value())
                .isEqualTo(404);
    }

    @Test
    void imagesAreOwnershipCheckedAndOnlyPublicWhenReferenced() {
        Owner owner = newOwner("Pictures Shop");
        Map<String, Object> draft = createSite(owner, "restaurant");
        String subdomain = (String) draft.get("subdomain");
        String heroId = (String) sectionOfType(draft, "HERO").get("id");

        String used = uploadPng(owner);
        String unused = uploadPng(owner);
        ResponseEntity<Map> withImage = call(HttpMethod.PUT, base(owner) + "/sections/" + heroId, owner,
                Map.of("content", Map.of("headline", "Our kitchen", "imageAssetId", used)));
        assertThat(withImage.getStatusCode().value()).isEqualTo(200);

        // another business's picture cannot be referenced
        Owner other = newOwner("Other Shop");
        String foreign = uploadPng(other);
        assertThat(call(HttpMethod.PUT, base(owner) + "/sections/" + heroId, owner,
                Map.of("content", Map.of("headline", "Hi", "imageAssetId", foreign)))
                .getStatusCode().value()).isEqualTo(400);

        call(HttpMethod.POST, base(owner) + "/publish", owner, null);
        ResponseEntity<byte[]> pub = rest.getForEntity("/api/v1/public/sites/" + subdomain + "/images/" + used,
                byte[].class);
        assertThat(pub.getStatusCode().value()).isEqualTo(200);
        assertThat(pub.getHeaders().getContentType().toString()).isEqualTo("image/png");
        assertThat(pub.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");

        // uploaded but not used on the site: not public
        assertThat(rest.getForEntity("/api/v1/public/sites/" + subdomain + "/images/" + unused, byte[].class)
                .getStatusCode().value()).isEqualTo(404);

        // owner can read their own picture while signed in
        assertThat(rest.exchange("/api/v1/businesses/" + owner.businessId() + "/assets/" + unused,
                HttpMethod.GET, new HttpEntity<>(owner.headers()), byte[].class).getStatusCode().value())
                .isEqualTo(200);
    }

    @Test
    void addressesAreUniqueAndCheckedBeforeUse() {
        // unique name per run so repeated runs on the same database do not collide
        String name = "Address Trial " + UUID.randomUUID().toString().substring(0, 6);
        Owner first = newOwner(name);
        Owner second = newOwner(name);
        String taken = (String) createSite(first, "service-business").get("subdomain");
        String second2 = taken + "-2";
        assertThat(createSite(second, "service-business").get("subdomain")).isEqualTo(second2);

        // the first business holds `taken`; the second holds `second2`
        Map<String, Object> takenCheck = call(HttpMethod.GET,
                base(second) + "/address/check?name=" + taken, second, null).getBody();
        assertThat(takenCheck.get("available")).isEqualTo(false);
        Map<String, Object> ownCheck = call(HttpMethod.GET,
                base(second) + "/address/check?name=" + second2, second, null).getBody();
        assertThat(ownCheck.get("available")).isEqualTo(true);

        assertThat(call(HttpMethod.PUT, base(second) + "/address", second,
                Map.of("subdomain", taken)).getStatusCode().value()).isEqualTo(409);
        assertThat(call(HttpMethod.PUT, base(second) + "/address", second,
                Map.of("subdomain", "www")).getStatusCode().value()).isEqualTo(400);
        assertThat(call(HttpMethod.PUT, base(second) + "/address", second,
                Map.of("subdomain", second2)).getStatusCode().value()).isEqualTo(200);
        assertThat(call(HttpMethod.PUT, base(first) + "/address", first,
                Map.of("subdomain", second2)).getStatusCode().value()).isEqualTo(409);
    }

    @Test
    void crossTenantWebsiteAccessIsNotFound() {
        Owner a = newOwner("Tenant Alpha");
        Owner b = newOwner("Tenant Bravo");
        Map<String, Object> siteA = createSite(a, "service-business");
        String heroId = (String) sectionOfType(siteA, "HERO").get("id");

        assertThat(call(HttpMethod.GET, base(a), b, null).getStatusCode().value()).isEqualTo(404);
        assertThat(call(HttpMethod.PUT, base(a) + "/sections/" + heroId, b,
                Map.of("visible", false)).getStatusCode().value()).isEqualTo(404);
        assertThat(call(HttpMethod.POST, base(a) + "/publish", b, null).getStatusCode().value()).isEqualTo(404);
        assertThat(call(HttpMethod.PUT, base(a) + "/address", b,
                Map.of("subdomain", "stolen-site")).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void unknownTemplateIsRejected() {
        Owner owner = newOwner("Template Tester");
        assertThat(call(HttpMethod.POST, base(owner), owner, Map.of("templateCode", "does-not-exist"))
                .getStatusCode().value()).isEqualTo(400);
        List<?> templates = (List<?>) rest.exchange("/api/v1/templates", HttpMethod.GET,
                new HttpEntity<>(owner.headers()), List.class).getBody();
        assertThat(templates).hasSize(9);
    }

    @Test
    @SuppressWarnings("unchecked")
    void previewsShowEveryLookWithTheOwnersDetails_andCreateNothing() {
        String name = "Preview Salon " + UUID.randomUUID().toString().substring(0, 6);
        Owner owner = newOwner(name);

        ResponseEntity<List> res = rest.exchange(base(owner) + "/previews", HttpMethod.GET,
                new HttpEntity<>(owner.headers()), List.class);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        List<Map<String, Object>> previews = res.getBody();
        assertThat(previews).hasSize(9);
        for (Map<String, Object> p : previews) {
            Map<String, Object> site = (Map<String, Object>) p.get("site");
            assertThat(((Map<String, Object>) site.get("business")).get("name")).isEqualTo(name);
            List<Map<String, Object>> sections = (List<Map<String, Object>>) ((Map<String, Object>)
                    ((List<?>) site.get("pages")).get(0)).get("sections");
            assertThat(sections).isNotEmpty();
            assertThat(sections.get(0).get("type")).isEqualTo("HERO");
        }
        // The looks really differ in what they include
        assertThat(previews.stream().map(p -> p.get("code")).toList()).contains("restaurant", "salon-beauty");

        // Looking at previews creates no website
        assertThat(call(HttpMethod.GET, base(owner), owner, null).getStatusCode().value()).isEqualTo(404);

        // Another account cannot see this business's previews
        Owner rival = newOwner("Rival " + UUID.randomUUID().toString().substring(0, 6));
        assertThat(rest.exchange(base(owner) + "/previews", HttpMethod.GET,
                new HttpEntity<>(rival.headers()), Map.class).getStatusCode().value()).isEqualTo(404);
    }
}
