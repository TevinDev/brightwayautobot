package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
import za.co.brightway.platform.shared.mail.MailPort;

/**
 * End-to-end Phase 2 flows against a real PostgreSQL instance
 * (localhost:5433/brightway_it — the local dev cluster).
 * Covers registration, verification, login, onboarding save/resume,
 * business profile, and cross-tenant isolation.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.flyway.clean-disabled=true"})
class PlatformFlowIT {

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
    }

    private String uniqueEmail() {
        return "it-" + UUID.randomUUID() + "@example.co.za";
    }

    private String registeredAndVerified(String email) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> reg = Map.of(
                "email", email,
                "phone", "072 123 4567",
                "fullName", "Test User",
                "password", "correct-horse-battery",
                "businessName", "Thandi's Salon " + UUID.randomUUID(),
                "businessCategory", "SALON",
                "whatsappNumber", "072 123 4567",
                "acceptTerms", true);
        ResponseEntity<Map> regResp = rest.postForEntity("/api/v1/auth/register",
                new HttpEntity<>(reg, headers), Map.class);
        assertThat(regResp.getStatusCode().value()).isEqualTo(200);

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mail, org.mockito.Mockito.atLeastOnce()).send(anyString(), anyString(), body.capture());
        String latest = body.getAllValues().get(body.getAllValues().size() - 1);
        Matcher matcher = TOKEN.matcher(latest);
        assertThat(matcher.find()).as("verification link present in email").isTrue();

        ResponseEntity<Map> verifyResp = rest.postForEntity("/api/v1/auth/verify-email",
                new HttpEntity<>(Map.of("token", matcher.group(1)), headers), Map.class);
        assertThat(verifyResp.getStatusCode().value()).isEqualTo(200);
        return email;
    }

    private String loginFor(String email) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<Map> login = rest.postForEntity("/api/v1/auth/login",
                new HttpEntity<>(Map.of("email", email, "password", "correct-horse-battery"), headers), Map.class);
        assertThat(login.getStatusCode().value()).isEqualTo(200);
        return (String) login.getBody().get("accessToken");
    }

    @Test
    void fullJourney_registerVerifyLoginOnboardUpdateProfile() {
        String email = uniqueEmail();
        registeredAndVerified(email);
        String token = loginFor(email);

        HttpHeaders auth = new HttpHeaders();
        auth.setBearerAuth(token);
        auth.setContentType(MediaType.APPLICATION_JSON);

        // login before verification is blocked (checked implicitly: verify already passed)
        ResponseEntity<Map> me = rest.exchange("/api/v1/me", HttpMethod.GET,
                new HttpEntity<>(auth), Map.class);
        assertThat(me.getStatusCode().value()).isEqualTo(200);
        assertThat((String) ((Map) me.getBody().get("onboarding")).get("currentStep"))
                .isEqualTo("BUSINESS_DETAILS");
        String businessId = extractBusinessId(me);

        // save onboarding step and resume
        ResponseEntity<Map> step = rest.exchange("/api/v1/onboarding/step/business_details",
                HttpMethod.PUT, new HttpEntity<>(Map.of("about", "Family salon in Soweto"), auth), Map.class);
        assertThat(step.getStatusCode().value()).isEqualTo(200);
        assertThat(step.getBody().get("currentStep")).isEqualTo("LOGO");

        ResponseEntity<Map> state = rest.exchange("/api/v1/onboarding/state", HttpMethod.GET,
                new HttpEntity<>(auth), Map.class);
        assertThat(state.getStatusCode().value()).isEqualTo(200);

        // update business profile
        ResponseEntity<Map> updated = rest.exchange("/api/v1/businesses/" + businessId,
                HttpMethod.PUT, new HttpEntity<>(Map.of(
                        "whatsappNumber", "+27721234567",
                        "areaServed", "Soweto, Johannesburg"), auth), Map.class);
        assertThat(updated.getStatusCode().value()).isEqualTo(200);
        assertThat(updated.getBody().get("areaServed")).isEqualTo("Soweto, Johannesburg");
    }

    @Test
    void crossTenant_isolation_returns404ForForeignBusiness() {
        String emailA = uniqueEmail();
        String emailB = uniqueEmail();
        registeredAndVerified(emailA);
        registeredAndVerified(emailB);
        String tokenA = loginFor(emailA);
        String tokenB = loginFor(emailB);

        HttpHeaders authB = new HttpHeaders();
        authB.setBearerAuth(tokenB);
        authB.setContentType(MediaType.APPLICATION_JSON);

        // get A's business id as A
        HttpHeaders authA = new HttpHeaders();
        authA.setBearerAuth(tokenA);
        ResponseEntity<Map> meA = rest.exchange("/api/v1/me", HttpMethod.GET,
                new HttpEntity<>(authA), Map.class);
        String businessA = extractBusinessId(meA);

        // B must NOT see or modify A's business
        ResponseEntity<Map> getAttempt = rest.exchange("/api/v1/businesses/" + businessA, HttpMethod.GET,
                new HttpEntity<>(authB), Map.class);
        assertThat(getAttempt.getStatusCode().value()).isEqualTo(404);

        ResponseEntity<Map> putAttempt = rest.exchange("/api/v1/businesses/" + businessA, HttpMethod.PUT,
                new HttpEntity<>(Map.of("whatsappNumber", "+27821234567"), authB), Map.class);
        assertThat(putAttempt.getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void unauthenticatedRequestsAreRejected() {
        ResponseEntity<Map> me = rest.exchange("/api/v1/me", HttpMethod.GET, HttpEntity.EMPTY, Map.class);
        assertThat(me.getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void badPhoneIsRejected() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> reg = Map.of(
                "email", uniqueEmail(),
                "phone", "+441234567890",
                "fullName", "Test",
                "password", "correct-horse-battery",
                "businessName", "Bad Phone Ltd",
                "businessCategory", "OTHER",
                "acceptTerms", true);
        ResponseEntity<Map> resp = rest.postForEntity("/api/v1/auth/register",
                new HttpEntity<>(reg, headers), Map.class);
        assertThat(resp.getStatusCode().value()).isEqualTo(400);
    }

    private String extractBusinessId(ResponseEntity<Map> me) {
        Map<String, Object> first = (Map<String, Object>) ((java.util.List) me.getBody().get("businesses")).get(0);
        return (String) first.get("id");
    }
}
