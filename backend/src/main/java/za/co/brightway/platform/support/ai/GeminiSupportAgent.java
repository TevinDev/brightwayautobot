package za.co.brightway.platform.support.ai;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Gemini adapter for support answers. Enabled with brightway.ai.provider=gemini and GEMINI_API_KEY. */
@Component
@ConditionalOnProperty(name = "brightway.ai.provider", havingValue = "gemini")
public class GeminiSupportAgent implements AiSupportPort {

    private final RestClient client;
    private final String apiKey;
    private final String model;

    public GeminiSupportAgent(@Value("${brightway.ai.gemini.api-key:}") String apiKey,
                              @Value("${brightway.ai.gemini.model:gemini-3.5-flash-lite}") String model,
                              @Value("${brightway.ai.gemini.base-url:https://generativelanguage.googleapis.com}") String baseUrl,
                              @Value("${brightway.ai.gemini.support-timeout-seconds:20}") int timeoutSeconds) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("brightway.ai.provider=gemini requires GEMINI_API_KEY to be set.");
        }
        this.apiKey = apiKey;
        this.model = model;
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
    public Optional<String> answer(String subject, List<Turn> history, List<Article> articles) {
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", SupportPrompt.SYSTEM))),
                "contents", List.of(Map.of("role", "user",
                        "parts", List.of(Map.of("text", SupportPrompt.user(subject, history, articles))))),
                "generationConfig", Map.of("temperature", 0.3, "maxOutputTokens", 500));
        try {
            JsonNode response = client.post()
                    .uri("/v1beta/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            String text = response == null ? "" : response.path("candidates").path(0)
                    .path("content").path("parts").path(0).path("text").asText("").trim();
            if (text.isEmpty() || text.toUpperCase().startsWith(SupportPrompt.ESCALATE)) {
                return Optional.empty();
            }
            return Optional.of(text);
        } catch (Exception e) {
            // Never log the prompt or the key: the prompt contains customer-written text.
            throw new AiUnavailableException("Gemini request failed: " + e.getClass().getSimpleName(), e);
        }
    }
}
