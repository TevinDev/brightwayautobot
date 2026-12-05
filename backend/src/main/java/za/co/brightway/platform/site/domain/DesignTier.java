package za.co.brightway.platform.site.domain;

import za.co.brightway.platform.shared.entitlement.Features;

/**
 * Which plans may use a website look. The plan feature that unlocks a tier is read from the plan
 * (see EntitlementChecker), so the plan table decides who gets what.
 */
public enum DesignTier {
    ESSENTIAL(null, "Starter"),
    PLUS(Features.DESIGNS_PLUS, "Business"),
    PREMIUM(Features.DESIGNS_PREMIUM, "Professional");

    private final String feature;
    private final String lowestPlanName;

    DesignTier(String feature, String lowestPlanName) {
        this.feature = feature;
        this.lowestPlanName = lowestPlanName;
    }

    /** Plan feature that unlocks this tier, or null when every plan has it. */
    public String feature() {
        return feature;
    }

    /** Name of the cheapest plan that includes this tier, for messages to customers. */
    public String lowestPlanName() {
        return lowestPlanName;
    }

    public static DesignTier of(String value) {
        try {
            return value == null ? ESSENTIAL : valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ESSENTIAL;
        }
    }
}
