package za.co.brightway.platform.branding.ai;

import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Default when no AI provider is configured: suggestions come from templates only. */
@Component
@ConditionalOnProperty(name = "brightway.ai.provider", havingValue = "none", matchIfMissing = true)
public class DisabledLogoGenerator implements AiLogoPort {

    @Override
    public boolean enabled() {
        return false;
    }

    @Override
    public List<String> generate(LogoBrief brief, int count) {
        return List.of();
    }
}
