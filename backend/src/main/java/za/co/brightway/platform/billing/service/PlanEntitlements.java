package za.co.brightway.platform.billing.service;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.billing.domain.Plan;
import za.co.brightway.platform.billing.repo.PlanRepository;
import za.co.brightway.platform.billing.repo.SubscriptionRepository;
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.entitlement.EntitlementChecker;
import za.co.brightway.platform.shared.entitlement.Features;

/**
 * Plan features for a business: from its live (trial, active or past-due) subscription, otherwise from the
 * configured plan for unsubscribed businesses. A feature is included only when the plan's features
 * map holds the value true.
 */
@Service
public class PlanEntitlements implements EntitlementChecker {

    static final String NONE = "NONE";

    private final SubscriptionRepository subscriptions;
    private final PlanRepository plans;
    private final String unsubscribedPlan;
    private final int trialAiDrafts;

    public PlanEntitlements(SubscriptionRepository subscriptions, PlanRepository plans, AppProperties props) {
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.trialAiDrafts = props.billing() == null ? 3 : props.billing().trialAiDrafts();
        this.unsubscribedPlan = props.billing() == null || props.billing().unsubscribedPlan() == null
                ? NONE
                : props.billing().unsubscribedPlan().trim().toUpperCase();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean has(UUID businessId, String feature) {
        return planFor(businessId)
                .map(Plan::getFeatures)
                .map(features -> Boolean.TRUE.equals(features.getOrDefault(feature, false)))
                .orElse(false);
    }

    /**
     * A numeric allowance from the plan. AI drafts are capped while there is no paid plan (a free trial, or no
     * plan yet) so trials and sign-ups can't run up AI cost.
     */
    @Override
    @Transactional(readOnly = true)
    public int limit(UUID businessId, String feature) {
        Instant now = Instant.now();
        var live = subscriptions.findLive(businessId).filter(s -> s.isLiveAt(now));
        int fromPlan = planFor(businessId).map(Plan::getFeatures)
                .map(f -> f.get(feature))
                .map(v -> v instanceof Number n ? n.intValue() : 0)
                .orElse(0);
        if (Features.AI_DRAFTS.equals(feature)) {
            boolean paid = live.map(s -> !s.isTrial()).orElse(false);
            return paid ? fromPlan : trialAiDrafts;
        }
        return fromPlan;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> features(UUID businessId) {
        return planFor(businessId).map(Plan::getFeatures).orElse(Map.of());
    }

    private Optional<Plan> planFor(UUID businessId) {
        Optional<Plan> subscribed = subscriptions.findLive(businessId).filter(s -> s.isLiveAt(Instant.now())).flatMap(s -> plans.findById(s.getPlanId()));
        if (subscribed.isPresent() || NONE.equals(unsubscribedPlan)) {
            return subscribed;
        }
        return plans.findByCode(unsubscribedPlan);
    }
}
