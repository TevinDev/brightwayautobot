package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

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

/**
 * Phase 3 integration: Brand Starter. Runs against the local Postgres cluster
 * (localhost:5433/brightway_it).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.flyway.clean-disabled=true"})
class BrandFlowIT {

    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Autowired
    TestRestTemplate rest;

    @MockBean
    MailPort mail;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:postgresql://localhost:5433/brightway_it");
        registry.add("spring.datasource.username", () -> "brightway");
        registry.add("spring.datasource.password", () -> "brightway");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("brightway.security.jwt-secret", () -> "integration-test-secret-key-32-bytes-ok!");
        registry.add("brightway.storage.root", () -> "./target/test-storage-" + UUID.randomUUID());
    }

    private String uniqueEmail() {
        return "p3-" + UUID.randomUUID() + "@example.co.za";
    }

    /** Registers + verifies a business owner, returning their bearer token and business id. */
    private String[] ownerWithBusiness(String email) {
        HttpHeaders json = new HttpHeaders();
        json.setContentType(MediaType.APPLICATION_JSON);
        rest.postForEntity("/api/v1/auth/register", new HttpEntity<>(Map.of(
                "email", email,
                "phone", "072 123 4567",
                "fullName", "Owner",
                "password", "correct-horse-battery",
                "businessName", "Braithwaite Interiors " + UUID.randomUUID(),
                "businessCategory", "SALON", "acceptTerms", true), json), Map.class);

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mail, atLeastOnce()).send(anyString(), anyString(), body.capture());
        String latest = body.getAllValues().get(body.getAllValues().size() - 1);
        Matcher m = TOKEN.matcher(latest);
        assertThat(m.find()).isTrue();
        rest.postForEntity("/api/v1/auth/verify-email",
                new HttpEntity<>(Map.of("token", m.group(1)), json), Map.class);

        ResponseEntity<Map> login = rest.postForEntity("/api/v1/auth/login",
                new HttpEntity<>(Map.of("email", email, "password", "correct-horse-battery"), json), Map.class);
        String token = (String) login.getBody().get("accessToken");

        HttpHeaders auth = new HttpHeaders();
        auth.setBearerAuth(token);
        ResponseEntity<Map> me = rest.exchange("/api/v1/me", HttpMethod.GET, new HttpEntity<>(auth), Map.class);
        Map<String, Object> business = (Map<String, Object>) ((java.util.List) me.getBody().get("businesses")).get(0);
        return new String[]{token, (String) business.get("id")};
    }

    @Test
    void brandFlow_previewSaveDownloadRevert() {
        String[] owner = ownerWithBusiness(uniqueEmail());
        String token = owner[0];
        String businessId = owner[1];

        HttpHeaders auth = new HttpHeaders();
        auth.setBearerAuth(token);

        // starter kit: catalogues for a SALON business
        ResponseEntity<Map> kit = rest.exchange("/api/v1/businesses/" + businessId + "/brand-starter",
                HttpMethod.GET, new HttpEntity<>(auth), Map.class);
        assertThat(kit.getStatusCode().value()).isEqualTo(200);
        java.util.List palettes = (java.util.List) kit.getBody().get("palettes");
        java.util.List fonts = (java.util.List) kit.getBody().get("fonts");
        java.util.List templates = (java.util.List) kit.getBody().get("templates");
        assertThat(palettes).isNotEmpty();
        assertThat(fonts).isNotEmpty();
        assertThat(templates).isNotEmpty();
        Map<String, Object> firstPalette = (Map<String, Object>) palettes.get(0);
        Map<String, Object> firstFont = (Map<String, Object>) fonts.get(0);
        Map<String, Object> firstTemplate = (Map<String, Object>) templates.get(0);

        // deterministic preview
        HttpHeaders jsonAuth = new HttpHeaders();
        jsonAuth.setBearerAuth(token);
        jsonAuth.setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> previewReq = Map.of(
                "templateCode", firstTemplate.get("code"),
                "paletteId", firstPalette.get("id"),
                "fontId", firstFont.get("id"));
        ResponseEntity<String> preview1 = rest.exchange(
                "/api/v1/businesses/" + businessId + "/brand-starter/logo-preview",
                HttpMethod.POST, new HttpEntity<>(previewReq, jsonAuth), String.class);
        ResponseEntity<String> preview2 = rest.exchange(
                "/api/v1/businesses/" + businessId + "/brand-starter/logo-preview",
                HttpMethod.POST, new HttpEntity<>(previewReq, jsonAuth), String.class);
        assertThat(preview1.getStatusCode().value()).isEqualTo(200);
        assertThat(preview1.getBody()).isEqualTo(preview2.getBody());
        assertThat(preview1.getBody()).startsWith("<svg");

        // save brand from template
        ResponseEntity<Map> saved = rest.exchange(
                "/api/v1/businesses/" + businessId + "/brand/logo-template",
                HttpMethod.POST, new HttpEntity<>(previewReq, jsonAuth), Map.class);
        assertThat(saved.getStatusCode().value()).isEqualTo(200);
        String logoAssetId = (String) saved.getBody().get("logoAssetId");
        assertThat(logoAssetId).isNotNull();

        // downloads: SVG and PNG both byte-valid
        ResponseEntity<byte[]> svg = rest.exchange(
                "/api/v1/businesses/" + businessId + "/brand/logo?format=svg",
                HttpMethod.GET, new HttpEntity<>(auth), byte[].class);
        assertThat(svg.getStatusCode().value()).isEqualTo(200);
        assertThat(new String(svg.getBody())).startsWith("<svg");

        ResponseEntity<byte[]> png = rest.exchange(
                "/api/v1/businesses/" + businessId + "/brand/logo?format=png",
                HttpMethod.GET, new HttpEntity<>(auth), byte[].class);
        assertThat(png.getStatusCode().value()).isEqualTo(200);
        assertThat(png.getBody().length).isGreaterThan(1000);
        assertThat(png.getBody()[0] & 0xFF).isEqualTo(0x89); // PNG magic
        assertThat(png.getBody()[1] & 0xFF).isEqualTo(0x50);

        // look change creates a new version, revert restores the previous state
        Map<String, Object> look = Map.of("paletteId", "vivid-violet", "fontId", "modern-sans");
        ResponseEntity<Map> updated = rest.exchange(
                "/api/v1/businesses/" + businessId + "/brand/look",
                HttpMethod.PUT, new HttpEntity<>(look, jsonAuth), Map.class);
        assertThat(updated.getStatusCode().value()).isEqualTo(200);
        assertThat(updated.getBody().get("paletteId")).isEqualTo("vivid-violet");

        int currentVersion = (int) updated.getBody().get("version");
        ResponseEntity<Map> reverted = rest.exchange(
                "/api/v1/businesses/" + businessId + "/brand/revert/" + (currentVersion - 1),
                HttpMethod.POST, new HttpEntity<>(null, jsonAuth), Map.class);
        assertThat(reverted.getStatusCode().value()).isEqualTo(200);
        assertThat(reverted.getBody().get("paletteId")).isEqualTo(firstPalette.get("id"));
        assertThat(reverted.getBody().get("logoAssetId")).isEqualTo(logoAssetId);
    }

    @Test
    void uploadedLogoStoresSanitisedAsset() {
        String[] owner = ownerWithBusiness(uniqueEmail());
        String token = owner[0];
        String businessId = owner[1];

        HttpHeaders multipart = new HttpHeaders();
        multipart.setBearerAuth(token);
        multipart.setContentType(MediaType.MULTIPART_FORM_DATA);
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        String dirtySvg = "<svg xmlns=\"http://www.w3.org/2000/svg\" onload=\"evil()\">"
                + "<script>alert(1)</script><rect width=\"10\" height=\"10\" fill=\"blue\"/></svg>";
        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(MediaType.valueOf("image/svg+xml"));
        org.springframework.core.io.ByteArrayResource file =
                new org.springframework.core.io.ByteArrayResource(dirtySvg.getBytes()) {
                    @Override
                    public String getFilename() {
                        return "logo.svg";
                    }
                };
        parts.add("file", new HttpEntity<>(file, fileHeaders));
        ResponseEntity<Map> uploaded = rest.exchange(
                "/api/v1/businesses/" + businessId + "/brand/logo-upload",
                HttpMethod.POST, new HttpEntity<>(parts, multipart), Map.class);
        assertThat(uploaded.getStatusCode().value()).isEqualTo(200);
        String assetId = (String) uploaded.getBody().get("logoAssetId");
        assertThat(assetId).isNotNull();

        ResponseEntity<byte[]> downloaded = rest.exchange(
                "/api/v1/businesses/" + businessId + "/brand/logo",
                HttpMethod.GET, new HttpEntity<>(multipart), byte[].class);
        String stored = new String(downloaded.getBody());
        assertThat(stored).doesNotContain("onload");
        assertThat(stored).doesNotContain("script");
    }

    @Test
    void crossTenantBrandAccessIs404() {
        String[] ownerA = ownerWithBusiness(uniqueEmail());
        String[] ownerB = ownerWithBusiness(uniqueEmail());
        String tokenB = ownerB[0];
        String businessA = ownerA[1];

        HttpHeaders jsonAuth = new HttpHeaders();
        jsonAuth.setBearerAuth(tokenB);
        jsonAuth.setContentType(MediaType.APPLICATION_JSON);

        // B cannot read A's brand or starter kit
        assertThat(rest.exchange("/api/v1/businesses/" + businessA + "/brand",
                HttpMethod.GET, new HttpEntity<>(jsonAuth), Map.class).getStatusCode().value()).isEqualTo(404);
        assertThat(rest.exchange("/api/v1/businesses/" + businessA + "/brand-starter",
                HttpMethod.GET, new HttpEntity<>(jsonAuth), Map.class).getStatusCode().value()).isEqualTo(404);
    }
}
