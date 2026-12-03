package za.co.brightway.platform.onboarding.service;

import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.identity.domain.User;
import za.co.brightway.platform.onboarding.domain.OnboardingState;
import za.co.brightway.platform.onboarding.repo.OnboardingStateRepository;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.shared.web.CurrentUser;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.domain.BusinessMember;
import za.co.brightway.platform.tenancy.repo.BusinessMemberRepository;
import za.co.brightway.platform.tenancy.repo.BusinessRepository;

@Service
public class OnboardingService {

    private final OnboardingStateRepository states;
    private final BusinessRepository businesses;
    private final BusinessMemberRepository members;

    public OnboardingService(OnboardingStateRepository states, BusinessRepository businesses,
                             BusinessMemberRepository members) {
        this.states = states;
        this.businesses = businesses;
        this.members = members;
    }

    /** Called during registration (no security context yet) to create the tenant root. */
    @Transactional
    public Business createInitialBusiness(User user, String businessName, Business.Category category,
                                          String whatsappNumber) {
        Business business = businesses.save(new Business(businessName, category, user.getId()));
        business.updateProfile(null, whatsappNumber, null, null, null, null);
        businesses.save(business);
        members.save(new BusinessMember(business.getId(), user.getId(), BusinessMember.Role.OWNER));
        states.save(new OnboardingState(user.getId()));
        return business;
    }

    @Transactional
    public OnboardingState stateForCurrentUser() {
        return states.findByUserId(CurrentUser.get())
                .orElseGet(() -> states.save(new OnboardingState(CurrentUser.get())));
    }

    /**
     * Persists a step. Data is a free JSON object per step; server enforces the
     * step exists and stores an immutable snapshot of the current step's answers.
     */
    @Transactional
    public OnboardingState saveStep(String step, Map<String, Object> data) {
        OnboardingState.Step parsed;
        try {
            parsed = OnboardingState.Step.valueOf(step.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("UNKNOWN_STEP", "That onboarding step doesn't exist.");
        }
        OnboardingState state = stateForCurrentUser();
        state.saveStep(parsed, data);
        // advance linearly: next step after the one just saved (never backwards)
        OnboardingState.Step[] steps = OnboardingState.Step.values();
        int next = Math.min(parsed.ordinal() + 1, steps.length - 1);
        if (parsed.ordinal() >= state.getCurrentStep().ordinal()) {
            state.setCurrentStep(steps[next]);
        }
        return states.save(state);
    }
}
