package za.co.brightway.platform.shared.entitlement;

import java.util.UUID;
import za.co.brightway.platform.shared.error.ApiException;

/**
 * Answers "does this business's plan include this feature?". Defined here so feature modules
 * (site, publishing) can ask without depending on billing; billing provides the implementation.
 */
public interface EntitlementChecker {

    boolean has(UUID businessId, String feature);

    /** A numeric allowance in the plan (for example AI drafts per month). Zero when the plan has none. */
    default int limit(UUID businessId, String feature) {
        return 0;
    }

    /** Throws 402 PLAN_REQUIRED with a plain-language message when the plan does not include the feature. */
    default void require(UUID businessId, String feature) {
        if (!has(businessId, feature)) {
            throw new ApiException(402, "PLAN_REQUIRED", Features.upgradeMessage(feature));
        }
    }
}
