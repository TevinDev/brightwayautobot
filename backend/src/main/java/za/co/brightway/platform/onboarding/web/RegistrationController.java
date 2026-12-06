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
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.flags.FeatureFlags;
import za.co.brightway.platform.shared.legal.LegalVersions;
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
    private final FeatureFlags flags;
    private final AppProperties props;

    public RegistrationController(IdentityService identity, OnboardingService onboarding, FeatureFlags flags,
                                  AppProperties props) {
        this.identity = identity;
        this.onboarding = onboarding;
        this.flags = flags;
        this.props = props;
    }

    public record RegisterRequest(
            @Email @NotBlank String email,
            @NotBlank String phone,
            @NotBlank String fullName,
            @NotBlank String password,
            @NotBlank String businessName,
            @NotBlank String businessCategory,
            String whatsappNumber,
            boolean acceptTerms) {
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, String>> register(@Valid @RequestBody RegisterRequest request) {
        if (!flags.isEnabled(FeatureFlags.SIGNUPS_OPEN)) {
            return ResponseEntity.status(503).body(Map.of(
                    "code", "SIGNUPS_CLOSED",
                    "message", "We are not taking new sign-ups right now. Please try again soon."));
        }
        if (!request.acceptTerms()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "code", "CONSENT_REQUIRED",
                    "message", "Please agree to the terms of service and privacy policy to create your account."));
        }
        Business.Category category;
        try {
            category = Business.Category.valueOf(request.businessCategory().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "code", "VALIDATION_ERROR",
                    "message", "Choose the type of business you have."));
        }
        String whatsapp = request.whatsappNumber() != null ? request.whatsappNumber() : request.phone();
        User user = identity.register(request.email(), request.phone(), request.fullName(), request.password(),
                LegalVersions.CURRENT);
        onboarding.createInitialBusiness(user, request.businessName(), category, whatsapp);
        if (!props.security().requireEmailVerification()) {
            // Email confirmation is switched off: the first log-in confirms the account (IdentityService.login).
            return ResponseEntity.ok(Map.of(
                    "message", "Your account is ready. You can log in now.",
                    "email", user.getEmail(),
                    "verificationRequired", "false"));
        }
        return ResponseEntity.ok(Map.of(
                "message", "We sent you a confirmation link by email. Tap it to continue.",
                "email", user.getEmail(),
                "verificationRequired", "true"));
    }
}
