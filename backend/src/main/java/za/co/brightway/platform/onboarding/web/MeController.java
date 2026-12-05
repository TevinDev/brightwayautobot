package za.co.brightway.platform.onboarding.web;

import za.co.brightway.platform.shared.flags.FeatureFlags;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.identity.domain.User;
import za.co.brightway.platform.identity.service.IdentityService;
import za.co.brightway.platform.onboarding.domain.OnboardingState;
import za.co.brightway.platform.onboarding.service.OnboardingService;
import za.co.brightway.platform.shared.web.CurrentUser;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.service.TenantAccess;

@RestController
public class MeController {

    private final IdentityService identity;
    private final TenantAccess tenantAccess;
    private final OnboardingService onboarding;
    private final FeatureFlags flags;

    public MeController(IdentityService identity, TenantAccess tenantAccess, OnboardingService onboarding,
                        FeatureFlags flags) {
        this.identity = identity;
        this.tenantAccess = tenantAccess;
        this.onboarding = onboarding;
        this.flags = flags;
    }

    @GetMapping("/api/v1/me")
    public ResponseEntity<Map<String, Object>> me() {
        User user = identity.requireUser(CurrentUser.get());
        OnboardingState state = onboarding.stateForCurrentUser();
        List<Map<String, Object>> businesses = tenantAccess.myBusinesses().stream()
                .map(b -> Map.<String, Object>of(
                        "id", b.getId().toString(),
                        "name", b.getName(),
                        "category", b.getCategory().name()))
                .toList();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", user.getId().toString());
        body.put("email", user.getEmail());
        body.put("fullName", user.getFullName());
        body.put("phone", user.getPhone());
        body.put("status", user.getStatus().name());
        body.put("role", user.getRole().name());
        body.put("onboarding", Map.of(
                "currentStep", state.getCurrentStep().name(),
                "completed", state.isCompleted()));
        body.put("businesses", businesses);
        var add = onboarding.addWebsiteStatus();
        Map<String, Object> addWebsite = new LinkedHashMap<>();
        addWebsite.put("allowed", add.allowed());
        addWebsite.put("reason", add.reason());
        addWebsite.put("websites", add.websites());
        body.put("addWebsite", addWebsite);
        // Parts of the app that staff can switch on and off, so menus can hide what is not offered.
        body.put("features", Map.of("businessEmail", flags.isEnabled(FeatureFlags.BUSINESS_EMAIL)));
        return ResponseEntity.ok(body);
    }
}
