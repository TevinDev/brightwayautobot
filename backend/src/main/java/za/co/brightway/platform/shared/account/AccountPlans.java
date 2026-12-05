package za.co.brightway.platform.shared.account;

import java.util.UUID;

/**
 * What an account has paid for, across all of its websites. Defined here so feature modules
 * (onboarding) can ask without depending on billing; billing provides the implementation.
 */
public interface AccountPlans {

    /**
     * True when at least one of the user's websites has a paid plan that is in date:
     * not a free trial, not overdue.
     */
    boolean hasPaidPlan(UUID userId);

    /**
     * How many websites the account may have: the highest "max_websites" among its paid plans that are in
     * date. 0 when it has no paid plan.
     */
    int websiteAllowance(UUID userId);
}
