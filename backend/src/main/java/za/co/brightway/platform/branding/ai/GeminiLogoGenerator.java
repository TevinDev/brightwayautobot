package za.co.brightway.platform.branding.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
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
 * Google Gemini adapter (Generative Language API). Works on the free tier for development
 * and on paid Flash-Lite pricing in production; the model is configurable.
 * Enabled with brightway.ai.provider=gemini and GEMINI_API_KEY.
 */
@Component
@ConditionalOnProperty(name = "brightway.ai.provider", havingValue = "gemini")
public class GeminiLogoGenerator implements AiLogoPort {

    static final int MAX_ATTEMPTS = 3;

    private final RestClient client;
    private final ObjectMapper mapper;
    private final String apiKey;
    private final String model;
    private final int maxOutputTokensPerLogo;

    public GeminiLogoGenerator(ObjectMapper mapper,
                               @Value("${brightway.ai.gemini.api-key:}") String apiKey,
                               @Value("${brightway.ai.gemini.model:gemini-3.5-flash-lite}") String model,
                               @Value("${brightway.ai.gemini.base-url:https://generativelanguage.googleapis.com}") String baseUrl,
                               @Value("${brightway.ai.gemini.max-output-tokens-per-logo:1500}") int maxOutputTokensPerLogo,
                               @Value("${brightway.ai.gemini.timeout-seconds:30}") int timeoutSeconds) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "brightway.ai.provider=gemini requires GEMINI_API_KEY to be set.");
        }
        this.mapper = mapper;
        this.apiKey = apiKey;
        this.model = model;
        this.maxOutputTokensPerLogo = maxOutputTokensPerLogo;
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
    public List<String> generate(LogoBrief brief, int count) {
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", LogoPrompt.SYSTEM))),
                "contents", List.of(Map.of("role", "user",
                        "parts", List.of(Map.of("text", LogoPrompt.user(brief, count))))),
                "generationConfig", Map.of(
                        "temperature", 0.9,
                        "maxOutputTokens", maxOutputTokensPerLogo * count,
                        "responseMimeType", "application/json",
                        "responseSchema", Map.of("type", "ARRAY",
                                "items", Map.of("type", "STRING"))));
        try {
            JsonNode response = postWithRetry(body);
            String text = response == null ? "" : response.path("candidates").path(0)
                    .path("content").path("parts").path(0).path("text").asText("");
            JsonNode array = mapper.readTree(text);
            if (!array.isArray()) {
                throw new AiUnavailableException("Model did not return a JSON array.");
            }
            List<String> svgs = new ArrayList<>();
            for (JsonNode item : array) {
                if (item.isTextual() && svgs.size() < count) {
                    svgs.add(item.asText());
                }
            }
            return svgs;
        } catch (AiUnavailableException e) {
            throw e;
        } catch (Exception e) {
            // Never log the prompt or the key: the prompt contains customer-supplied text.
            throw new AiUnavailableException("Gemini request failed: " + e.getClass().getSimpleName(), e);
        }
    }

    /**
     * Gemini often answers 503 when the model is busy, or drops the connection. Those are retried
     * (after 1 s, then 2 s). Quota errors (429), bad requests and timeouts are not retried.
     */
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
                // A dropped connection is worth another try; a timeout is not (it would only make the owner wait longer).
                if (attempt >= MAX_ATTEMPTS || e.getCause() instanceof java.net.SocketTimeoutException) {
                    throw e;
                }
                Thread.sleep(1000L * attempt);
            }
        }
    }
}
