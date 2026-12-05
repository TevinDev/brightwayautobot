package za.co.brightway.platform.site.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Gemini adapter for website copy. Enabled with brightway.ai.provider=gemini and GEMINI_API_KEY, the same
 * settings the logo suggestions use.
 */
@Component
@ConditionalOnProperty(name = "brightway.ai.provider", havingValue = "gemini")
public class GeminiSiteWriter implements AiSitePort {

    static final int MAX_ATTEMPTS = 3;

    private final RestClient client;
    private final ObjectMapper mapper;
    private final String apiKey;
    private final String model;
    private final int maxOutputTokens;

    public GeminiSiteWriter(ObjectMapper mapper,
                            @Value("${brightway.ai.gemini.api-key:}") String apiKey,
                            @Value("${brightway.ai.gemini.model:gemini-3.5-flash-lite}") String model,
                            @Value("${brightway.ai.gemini.base-url:https://generativelanguage.googleapis.com}") String baseUrl,
                            @Value("${brightway.ai.gemini.max-output-tokens-per-site:4000}") int maxOutputTokens,
                            @Value("${brightway.ai.gemini.site-timeout-seconds:45}") int timeoutSeconds) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("brightway.ai.provider=gemini requires GEMINI_API_KEY to be set.");
        }
        this.mapper = mapper;
        this.apiKey = apiKey;
        this.model = model;
        this.maxOutputTokens = maxOutputTokens;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(timeoutSeconds).toMillis());
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public Map<String, Map<String, Object>> write(SiteBrief brief) {
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", SitePrompt.SYSTEM))),
                "contents", List.of(Map.of("role", "user",
                        "parts", List.of(Map.of("text", SitePrompt.user(brief))))),
                "generationConfig", Map.of(
                        "temperature", 0.7,
                        "maxOutputTokens", maxOutputTokens,
                        "responseMimeType", "application/json",
                        "responseSchema", SitePrompt.schema(brief.sections())));
        try {
            JsonNode response = postWithRetry(body);
            String text = response == null ? "" : response.path("candidates").path(0)
                    .path("content").path("parts").path(0).path("text").asText("");
            JsonNode root = mapper.readTree(text);
            if (!root.isObject()) {
                throw new AiUnavailableException("Model did not return a JSON object.");
            }
            Map<String, Map<String, Object>> out = new LinkedHashMap<>();
            for (String type : brief.sections()) {
                JsonNode node = root.path(type);
                if (node.isObject()) {
                    out.put(type, mapper.convertValue(node, new com.fasterxml.jackson.core.type.TypeReference<
                            LinkedHashMap<String, Object>>() { }));
                }
            }
            return out;
        } catch (AiUnavailableException e) {
            throw e;
        } catch (Exception e) {
            // Never log the prompt or the key: the prompt contains customer-supplied text.
            throw new AiUnavailableException("Gemini request failed: " + e.getClass().getSimpleName(), e);
        }
    }

    /** 503s and dropped connections are retried (after 1 s, then 2 s). Quota errors, bad requests and timeouts are not. */
    private JsonNode postWithRetry(Map<String, Object> body) throws InterruptedException {
        for (int attempt = 1; ; attempt++) {
            try {
                return client.post()
                        .uri("/v1beta/models/{model}:generateContent", model)
                        .header("x-goog-api-key", apiKey)
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class);
            } catch (HttpServerErrorException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                Thread.sleep(1000L * attempt);
            } catch (ResourceAccessException e) {
                if (attempt >= MAX_ATTEMPTS || e.getCause() instanceof java.net.SocketTimeoutException) {
                    throw e;
                }
                Thread.sleep(1000L * attempt);
            }
        }
    }
}
