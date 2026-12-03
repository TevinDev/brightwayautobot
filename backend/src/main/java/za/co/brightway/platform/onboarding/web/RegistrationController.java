package za.co.brightway.platform.onboarding.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.identity.domain.User;
import za.co.brightway.platform.identity.service.IdentityService;
import za.co.brightway.platform.onboarding.service.OnboardingService;
import za.co.brightway.platform.tenancy.domain.Business;

/**
 * Single-screen registration: creates the account, the business (tenant root)
 * and the onboarding state in one transaction.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class RegistrationController {

    private final IdentityService identity;
    private final OnboardingService onboarding;

    public RegistrationController(IdentityService identity, OnboardingService onboarding) {
        this.identity = identity;
        this.onboarding = onboarding;
    }

    public record RegisterRequest(
            @Email @NotBlank String email,
            @NotBlank String phone,
            @NotBlank String fullName,
            @NotBlank String password,
            @NotBlank String businessName,
            @NotBlank String businessCategory,
            String whatsappNumber) {
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, String>> register(@Valid @RequestBody RegisterRequest request) {
        Business.Category category;
        try {
            category = Business.Category.valueOf(request.businessCategory().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "code", "VALIDATION_ERROR",
                    "message", "Choose the type of business you have."));
        }
        String whatsapp = request.whatsappNumber() != null ? request.whatsappNumber() : request.phone();
        User user = identity.register(request.email(), request.phone(), request.fullName(), request.password());
        onboarding.createInitialBusiness(user, request.businessName(), category, whatsapp);
        return ResponseEntity.ok(Map.of(
                "message", "We sent you a confirmation link by email. Tap it to continue.",
                "email", user.getEmail()));
    }
}
