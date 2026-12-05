package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

/** Shared plumbing for integration tests: real Postgres (brightway_it), real HTTP, mail captured. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.flyway.clean-disabled=true"})
public abstract class ApiTestSupport {

    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Autowired
    protected TestRestTemplate rest;

    @MockBean
    protected MailPort mail;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:postgresql://localhost:5433/brightway_it");
        registry.add("spring.datasource.username", () -> "brightway");
        registry.add("spring.datasource.password", () -> "brightway");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("brightway.security.jwt-secret", () -> "integration-test-secret-key-32-bytes-ok!");
        registry.add("brightway.storage.root", () -> "./target/test-storage-" + UUID.randomUUID());
        // Older flow tests publish without a subscription. Billing tests set their own plan rules.
        registry.add("brightway.billing.unsubscribed-plan", () -> "STARTER");
        registry.add("brightway.publishing.base-domain", () -> "brightwaydigital.co.za");
        // All flow tests share one application context and sign up from the same address, so the per-minute
        // sign-in limit (10 in production) would make later test classes fail depending on run order.
        registry.add("brightway.rate-limit.auth-per-minute", () -> "10000");
    }

    /** A signed-in customer: bearer token, user id, business id. */
    public record Owner(String token, String email, String businessId) {
        public HttpHeaders headers() {
            HttpHeaders h = new HttpHeaders();
            h.setBearerAuth(token);
            h.setContentType(MediaType.APPLICATION_JSON);
            return h;
        }
    }

    protected Owner newOwner(String businessName) {
        return newOwner(businessName, "SALON");
    }

    protected Owner newOwner(String businessName, String category) {
        String email = "it-" + UUID.randomUUID() + "@example.co.za";
        HttpHeaders json = new HttpHeaders();
        json.setContentType(MediaType.APPLICATION_JSON);
        rest.postForEntity("/api/v1/auth/register", new HttpEntity<>(Map.of(
                "email", email, "phone", "072 123 4567", "fullName", "Owner " + email.substring(3, 9),
                "password", "correct-horse-battery", "businessName", businessName,
                "businessCategory", category, "acceptTerms", true), json), Map.class);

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
        return new Owner(token, email, businessId);
    }

    @SuppressWarnings("rawtypes")
    protected ResponseEntity<Map> call(HttpMethod method, String url, Owner who, Object body) {
        return rest.exchange(url, method, new HttpEntity<>(body, who == null ? new HttpHeaders() : who.headers()),
                Map.class);
    }

    protected String biz(Owner who) {
        return "/api/v1/businesses/" + who.businessId();
    }

    @SuppressWarnings("unchecked")
    protected Map<String, Object> createAndPublishSite(Owner who, String template) {
        ResponseEntity<Map> created = call(HttpMethod.POST, biz(who) + "/website", who, Map.of("templateCode", template));
        assertThat(created.getStatusCode().value()).isEqualTo(200);
        assertThat(call(HttpMethod.POST, biz(who) + "/website/publish", who, null).getStatusCode().value())
                .isEqualTo(200);
        return (Map<String, Object>) created.getBody();
    }

    protected int status(ResponseEntity<?> response) {
        return response.getStatusCode().value();
    }
}
