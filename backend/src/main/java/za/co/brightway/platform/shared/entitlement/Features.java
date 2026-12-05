package za.co.brightway.platform.shared.entitlement;

/** Plan feature keys. They match the keys in subscription_plans.features. */
public final class Features {

    public static final String PUBLISH = "publish";
    public static final String CUSTOM_DOMAIN = "custom_domain";
    public static final String WHATSAPP = "whatsapp";
    public static final String EXTRA_SECTIONS = "extra_sections";
    public static final String ANALYTICS = "analytics";
    public static final String ECOMMERCE = "ecommerce";
    /** Website looks beyond the Essential ones (Business plan and above). */
    public static final String DESIGNS_PLUS = "designs_plus";
    /** Premium website looks (Professional plan and above). */
    public static final String DESIGNS_PREMIUM = "designs_premium";
    /** Every colour scheme, not just the ones suggested for the business type. */
    public static final String ALL_PALETTES = "all_palettes";
    /** Number of AI site drafts per month (a limit, read with EntitlementChecker.limit). */
    public static final String AI_DRAFTS = "ai_site_drafts_per_month";

    /** How many websites an account may have (a limit). Read from the account's best paid plan. */
    public static final String MAX_WEBSITES = "max_websites";

    private Features() {
    }

    public static String upgradeMessage(String feature) {
        return switch (feature) {
            case PUBLISH -> "Choose a plan to put your website online. You can build and preview for free.";
            case CUSTOM_DOMAIN -> "Using your own domain is part of the Business plan. You can upgrade any time.";
            case WHATSAPP -> "WhatsApp buttons are part of the Business plan. You can upgrade any time.";
            case EXTRA_SECTIONS -> "Extra sections are part of the Business plan. You can upgrade any time.";
            case ANALYTICS -> "Visitor numbers are part of the Professional plan. You can upgrade any time.";
            case ECOMMERCE -> "An online shop is part of the E-commerce plan. You can upgrade any time.";
            default -> "Your plan doesn't include this yet. You can upgrade any time.";
        };
    }
}
