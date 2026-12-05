package za.co.brightway.platform.billing.service;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.billing.domain.Plan;
import za.co.brightway.platform.billing.repo.PlanRepository;
import za.co.brightway.platform.billing.repo.SubscriptionRepository;
import za.co.brightway.platform.shared.account.AccountPlans;
import za.co.brightway.platform.shared.entitlement.Features;

/** Billing's answer to AccountPlans: what has this account paid for, across all of its websites? */
@Service
public class PaidAccounts implements AccountPlans {

    private final SubscriptionRepository subscriptions;
    private final PlanRepository plans;

    public PaidAccounts(SubscriptionRepository subscriptions, PlanRepository plans) {
        this.subscriptions = subscriptions;
        this.plans = plans;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPaidPlan(UUID userId) {
        return subscriptions.hasPaidPlan(userId, Instant.now());
    }

    @Override
    @Transactional(readOnly = true)
    public int websiteAllowance(UUID userId) {
        return subscriptions.findPaidForAccount(userId, Instant.now()).stream()
                .map(s -> plans.findById(s.getPlanId()).map(Plan::getFeatures).map(f -> f.get(Features.MAX_WEBSITES)))
                .mapToInt(v -> v.filter(Number.class::isInstance).map(n -> ((Number) n).intValue()).orElse(1))
                .max()
                .orElse(0);
    }
}
