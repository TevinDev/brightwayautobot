package za.co.brightway.platform.support.ai;

import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Default when no AI provider is configured: every request waits for a person. */
@Component
@ConditionalOnProperty(name = "brightway.ai.provider", havingValue = "none", matchIfMissing = true)
public class DisabledSupportAgent implements AiSupportPort {

    @Override
    public boolean enabled() {
        return false;
    }

    @Override
    public Optional<String> answer(String subject, List<Turn> history, List<Article> articles) {
        throw new AiUnavailableException("AI is not configured.");
    }
}
