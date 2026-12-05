package za.co.brightway.platform.onboarding.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.onboarding.service.OnboardingService;
import za.co.brightway.platform.tenancy.domain.Business;

/** Adds another website (business) to the signed-in account. Needs a paid plan on the account. */
@RestController
public class AdditionalWebsiteController {

    public record AddWebsiteRequest(@NotBlank String businessName, @NotBlank String businessCategory,
                                    String whatsappNumber) {
    }

    private final OnboardingService onboarding;

    public AdditionalWebsiteController(OnboardingService onboarding) {
        this.onboarding = onboarding;
    }

    @PostMapping("/api/v1/businesses")
    public ResponseEntity<Map<String, Object>> add(@Valid @RequestBody AddWebsiteRequest request) {
        Business b = onboarding.createAdditionalBusiness(request.businessName(), request.businessCategory(),
                request.whatsappNumber());
        return ResponseEntity.ok(Map.of("id", b.getId().toString(), "name", b.getName(),
                "category", b.getCategory().name()));
    }
}
