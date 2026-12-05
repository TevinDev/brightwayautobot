package za.co.brightway.platform.site.ai;

import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Default when no AI provider is configured: the AI website writer is switched off. */
@Component
@ConditionalOnProperty(name = "brightway.ai.provider", havingValue = "none", matchIfMissing = true)
public class DisabledSiteWriter implements AiSitePort {

    @Override
    public boolean enabled() {
        return false;
    }

    @Override
    public Map<String, Map<String, Object>> write(SiteBrief brief) {
        throw new AiUnavailableException("AI is not configured.");
    }
}
