package za.co.brightway.platform.branding.ai;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.branding.service.BrandService;

@RestController
public class LogoSuggestionController {

    private final LogoSuggestionService suggestions;
    private final BrandService brand;

    public LogoSuggestionController(LogoSuggestionService suggestions, BrandService brand) {
        this.suggestions = suggestions;
        this.brand = brand;
    }

    public record SaveAiLogoRequest(String svg) {
    }

    /** Suggests logos from the business's saved details. Body is optional. */
    @PostMapping("/api/v1/businesses/{id}/brand/logo-suggestions")
    public ResponseEntity<LogoSuggestionService.Suggestions> suggest(
            @PathVariable UUID id,
            @RequestBody(required = false) LogoSuggestionService.SuggestRequest request) {
        return ResponseEntity.ok(suggestions.suggest(id, request));
    }

    /** Saves an AI suggestion the owner picked. The SVG is validated again server-side. */
    @PostMapping("/api/v1/businesses/{id}/brand/logo-suggestions/save")
    public ResponseEntity<Map<String, Object>> save(@PathVariable UUID id,
                                                    @RequestBody SaveAiLogoRequest request) {
        return ResponseEntity.ok(brand.saveGeneratedLogo(id, request.svg()));
    }
}
