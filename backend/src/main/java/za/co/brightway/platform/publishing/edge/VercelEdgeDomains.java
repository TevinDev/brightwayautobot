package za.co.brightway.platform.publishing.edge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Adds and removes customer domains on the Vercel project that serves the website app.
 * Enabled with brightway.edge.provider=vercel (VERCEL_API_TOKEN, VERCEL_PROJECT_ID, optional VERCEL_TEAM_ID).
 *
 * <p>Uses Vercel's project domain API: POST /v10/projects/{id}/domains to add, GET /v9/projects/{id}/domains/{domain}
 * to read and DELETE on the same path to remove. A domain that is already on this project counts as success, so
 * attaching twice is safe.
 */
@Component
@ConditionalOnProperty(name = "brightway.edge.provider", havingValue = "vercel")
public class VercelEdgeDomains implements EdgeDomainPort {

    private static final Logger log = LoggerFactory.getLogger(VercelEdgeDomains.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String baseUrl;
    private final String token;
    private final String projectId;
    private final String teamId;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public VercelEdgeDomains(@Value("${brightway.edge.vercel.api-url:https://api.vercel.com}") String baseUrl,
                             @Value("${brightway.edge.vercel.token:}") String token,
                             @Value("${brightway.edge.vercel.project-id:}") String projectId,
                             @Value("${brightway.edge.vercel.team-id:}") String teamId) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.token = token;
        this.projectId = projectId;
        this.teamId = teamId;
    }

    @PostConstruct
    void validate() {
        if (token.isBlank() || projectId.isBlank()) {
            throw new IllegalStateException("brightway.edge.provider=vercel needs VERCEL_API_TOKEN and VERCEL_PROJECT_ID.");
        }
        log.info("Vercel is active: customer domains are added to project {}.", projectId);
    }

    @Override
    public String providerName() {
        return "vercel";
    }

    @Override
    public boolean isNoop() {
        return false;
    }

    @Override
    public void attach(String domain) {
        Reply added = call("POST", "/v10/projects/" + enc(projectId) + "/domains", Map.of("name", domain));
        if (added.status() == 409) {
            // Already added. That is fine only if it is on THIS project and not on someone else's.
            Reply existing = call("GET", domainPath(domain), null);
            if (existing.status() == 200) {
                return;
            }
            throw new IllegalStateException("Vercel says " + domain + " is in use elsewhere (HTTP " + added.status() + ").");
        }
        if (added.status() >= 300) {
            throw new IllegalStateException("Vercel refused to add " + domain + ": " + added.summary());
        }
        // The domain was added, but Vercel may still want proof of ownership if it is on another Vercel account.
        if (added.json() != null && added.json().has("verified") && !added.json().path("verified").asBoolean(true)) {
            throw new IllegalStateException("Vercel needs extra ownership proof for " + domain
                    + " (it is registered on another Vercel account).");
        }
    }

    @Override
    public void detach(String domain) {
        Reply removed = call("DELETE", domainPath(domain), null);
        if (removed.status() >= 300 && removed.status() != 404) {
            throw new IllegalStateException("Vercel refused to remove " + domain + ": " + removed.summary());
        }
    }

    // ---- HTTP ----

    private record Reply(int status, JsonNode json) {
        String summary() {
            if (json != null && json.path("error").has("message")) {
                return "HTTP " + status + " " + json.path("error").path("code").asText("") + " "
                        + json.path("error").path("message").asText("");
            }
            return "HTTP " + status;
        }
    }

    private String domainPath(String domain) {
        return "/v9/projects/" + enc(projectId) + "/domains/" + enc(domain);
    }

    private Reply call(String method, String path, Map<String, Object> body) {
        String url = baseUrl + path + (teamId.isBlank() ? "" : "?teamId=" + enc(teamId));
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + token);
            if (body != null) {
                b.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
            } else {
                b.method(method, HttpRequest.BodyPublishers.noBody());
            }
            HttpResponse<String> response = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode json = null;
            try {
                json = response.body() == null || response.body().isBlank() ? null : JSON.readTree(response.body());
            } catch (Exception ignored) {
                // a reply that is not JSON is reported by its status code alone
            }
            return new Reply(response.statusCode(), json);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Vercel call was interrupted.", e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not reach Vercel: " + e.getMessage(), e);
        }
    }

    private static String enc(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }
}
