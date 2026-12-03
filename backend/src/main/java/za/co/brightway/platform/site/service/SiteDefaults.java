package za.co.brightway.platform.site.service;

import java.util.List;
import java.util.Map;
import za.co.brightway.platform.site.domain.SectionType;
import za.co.brightway.platform.tenancy.domain.Business;

/** Starting content for a new website, so the customer never sees a blank page. */
public final class SiteDefaults {

    private SiteDefaults() {
    }

    public static Map<String, Object> forSection(SectionType type, Business business) {
        return switch (type) {
            case HERO -> SiteMaps.of(
                    "headline", business.getName(),
                    "subheadline", tagline(business),
                    "ctaLabel", "Chat to us on WhatsApp");
            case ABOUT -> SiteMaps.of(
                    "title", "About us",
                    "body", clip(business.getDescription() != null
                            ? business.getDescription()
                            : "Tell your customers who you are and what makes you different.", 2000));
            case SERVICES -> SiteMaps.of(
                    "title", servicesTitle(business),
                    "items", List.of(
                            SiteMaps.of("name", "Your first service",
                                    "description", "Describe what the customer gets."),
                            SiteMaps.of("name", "Another service",
                                    "description", "Add a short description and an optional price.")));
            case GALLERY -> SiteMaps.of("title", "Our work", "imageAssetIds", List.of());
            case HOURS -> SiteMaps.of("title", "Opening hours");
            case LOCATION -> SiteMaps.of("title", "Find us");
            case CONTACT -> SiteMaps.of("title", "Contact us");
            case WHATSAPP_CTA -> SiteMaps.of(
                    "title", "Chat with us",
                    "note", "Send us a WhatsApp message and we will reply as soon as we can.");
        };
    }

    private static String tagline(Business business) {
        if (business.getDescription() != null && !business.getDescription().isBlank()) {
            return clip(business.getDescription(), 240);
        }
        String area = business.getAreaServed();
        return clip("Welcome to " + business.getName() + (area != null ? " in " + area : ""), 240);
    }

    private static String servicesTitle(Business business) {
        return switch (business.getCategory()) {
            case RESTAURANT, FOOD -> "Our menu";
            default -> "What we offer";
        };
    }

    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
