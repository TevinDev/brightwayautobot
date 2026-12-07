package za.co.brightway.platform.onboarding.service;

import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.identity.domain.User;
import za.co.brightway.platform.onboarding.domain.OnboardingState;
import za.co.brightway.platform.onboarding.repo.OnboardingStateRepository;
import za.co.brightway.platform.shared.account.AccountPlans;
import za.co.brightway.platform.shared.config.AppProperties;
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
    private final AccountPlans accountPlans;
    private final int maxWebsites;

    public OnboardingService(OnboardingStateRepository states, BusinessRepository businesses,
                             BusinessMemberRepository members, AccountPlans accountPlans, AppProperties props) {
        this.states = states;
        this.businesses = businesses;
        this.members = members;
        this.accountPlans = accountPlans;
        this.maxWebsites = props.billing().maxWebsitesPerAccount();
    }

    /** Whether the signed-in account may add another website now, and if not, why. */
    public record AddWebsite(boolean allowed, String reason, int websites, int max) {
    }

    @Transactional(readOnly = true)
    public AddWebsite addWebsiteStatus() {
        UUID userId = CurrentUser.get();
        int owned = businesses.findByOwnerUserId(userId).size();
        if (owned >= maxWebsites) {
            return new AddWebsite(false, "You've reached the limit of " + maxWebsites + " websites on one account. "
                    + "Please contact us through the Support page if you need more.", owned, maxWebsites);
        }
        if (!accountPlans.hasPaidPlan(userId)) {
            return new AddWebsite(false, "You can add more websites once you've paid for a plan on your first "
                    + "website. Choose a plan for it first.", owned, maxWebsites);
        }
        int allowed = Math.min(maxWebsites, accountPlans.websiteAllowance(userId));
        if (owned >= allowed) {
            return new AddWebsite(false, "Your plan includes " + allowed + (allowed == 1 ? " website" : " websites")
                    + ". Upgrade one of your plans to add more.", owned, allowed);
        }
        return new AddWebsite(true, null, owned, allowed);
    }

    /**
     * Adds a website (a separate business with its own logo, shop, domains and plan) to the signed-in
     * account. It is free to build and preview. It goes online only with its own plan, and gets no new
     * free trial (the account's one trial is shared).
     */
    @Transactional
    public Business createAdditionalBusiness(String name, String category, String whatsappNumber) {
        UUID userId = CurrentUser.get();
        String cleaned = name == null ? "" : name.replaceAll("\\p{Cntrl}", "").trim();
        if (cleaned.isEmpty() || cleaned.length() > 120) {
            throw ApiException.badRequest("INVALID_NAME", "Please enter a business name of up to 120 characters.");
        }
        Business.Category parsed;
        try {
            parsed = Business.Category.valueOf(category == null ? "" : category.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_CATEGORY", "Choose the type of business this website is for.");
        }
        AddWebsite status = addWebsiteStatus();
        if (!status.allowed()) {
            boolean limit = status.websites() >= status.max();
            throw new ApiException(limit ? 409 : 402, limit ? "TOO_MANY_WEBSITES" : "PAID_PLAN_REQUIRED",
                    status.reason());
        }
        if (businesses.findByNameIgnoreCaseAndOwnerUserId(cleaned, userId).isPresent()) {
            throw ApiException.conflict("NAME_IN_USE", "You already have a website called " + cleaned + ".");
        }
        Business business = businesses.save(new Business(cleaned, parsed, userId));
        business.updateProfile(null, whatsappNumber == null ? null : whatsappNumber.trim(), null, null, null, null);
        businesses.save(business);
        members.save(new BusinessMember(business.getId(), userId, BusinessMember.Role.OWNER));
        return business;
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
