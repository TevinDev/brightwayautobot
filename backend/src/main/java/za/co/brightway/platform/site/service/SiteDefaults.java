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
                            : aboutCopy(business), 2000));
            case SERVICES -> SiteMaps.of(
                    "title", servicesTitle(business),
                    "items", starterServices(business));
            case GALLERY -> SiteMaps.of("title", "Our work", "imageAssetIds", List.of());
            case HOURS -> SiteMaps.of("title", "Opening hours");
            case LOCATION -> SiteMaps.of("title", "Find us");
            case CONTACT -> SiteMaps.of("title", "Contact us");
            case TESTIMONIALS -> SiteMaps.of(
                    "title", "What our customers say",
                    "items", List.of(
                            SiteMaps.of("name", "A happy customer",
                                    "quote", "Add a short, honest review from one of your customers here."),
                            SiteMaps.of("name", "Another customer",
                                    "quote", "Reviews build trust. Ask your best customers if you may share their words.")));
            case FAQ -> SiteMaps.of(
                    "title", "Questions and answers",
                    "items", starterFaq(business));
            case STATS -> SiteMaps.of("title", "Our track record", "items", List.of());
            case PROCESS -> SiteMaps.of(
                    "title", "How it works",
                    "intro", "Getting started is simple.",
                    "items", List.of(
                            SiteMaps.of("title", "Get in touch",
                                    "description", "Message us on WhatsApp or call. Tell us what you need."),
                            SiteMaps.of("title", "Get a clear quote",
                                    "description", "We explain the options and the price before we start."),
                            SiteMaps.of("title", "We get it done",
                                    "description", "Quality work, delivered when we promised.")));
            case WHY_US -> SiteMaps.of(
                    "title", "Why choose " + business.getName(),
                    "intro", "What you can expect when you work with us.",
                    "items", List.of(
                            SiteMaps.of("title", "Clear communication",
                                    "description", "We reply quickly and keep you updated."),
                            SiteMaps.of("title", "Fair, upfront pricing",
                                    "description", "No surprises. You know the cost before we begin."),
                            SiteMaps.of("title", "Quality you can rely on",
                                    "description", "We take pride in doing the job properly.")));
            case WHATSAPP_CTA -> SiteMaps.of(
                    "title", "Chat with us",
                    "note", "Send us a WhatsApp message and we will reply as soon as we can.");
        };
    }

    private static String group(Business business) {
        if (business.getCategory() == null) {
            return "OTHER";
        }
        return switch (business.getCategory()) {
            case SALON, BEAUTY -> "BEAUTY";
            case PLUMBING, ELECTRICAL, CONSTRUCTION -> "TRADE";
            case RESTAURANT, FOOD -> "FOOD";
            case CLOTHING, RETAIL -> "RETAIL";
            case CONSULTING, PROFESSIONAL -> "PRO";
            case STARTUP, FREELANCER -> "CREATIVE";
            default -> "OTHER";
        };
    }

    private static String heroLine(Business business) {
        return switch (group(business)) {
            case "BEAUTY" -> "Look good, feel great. Beauty care you can trust";
            case "TRADE" -> "Reliable, qualified and on time. Quality workmanship you can trust";
            case "FOOD" -> "Fresh, honest food made with care";
            case "RETAIL" -> "Quality products you will love, at fair prices";
            case "PRO" -> "Clear, practical advice to help you move forward";
            case "CREATIVE" -> "Smart ideas, well made, delivered on time";
            default -> "Friendly service and quality you can count on";
        };
    }

    private static String aboutCopy(Business business) {
        String name = business.getName();
        String area = business.getAreaServed() != null && !business.getAreaServed().isBlank()
                ? " in " + business.getAreaServed() : "";
        return switch (group(business)) {
            case "BEAUTY" -> name + " is a beauty business" + area + " built on care, hygiene and attention to detail. "
                    + "Every client leaves feeling relaxed and looking their best.";
            case "TRADE" -> name + " provides dependable workmanship" + area + ". We arrive when we say we will, "
                    + "explain the work in plain language and leave your property clean and tidy.";
            case "FOOD" -> name + " serves honest food" + area + ", prepared fresh with quality ingredients. "
                    + "Come and enjoy a meal with us, or order for your next event.";
            case "RETAIL" -> name + " brings you carefully chosen products" + area + ". "
                    + "We focus on quality, fair prices and friendly service.";
            case "PRO" -> name + " offers professional guidance" + area + ". We listen first, "
                    + "then give you clear advice and a practical plan.";
            case "CREATIVE" -> name + " helps customers" + area + " turn ideas into results. "
                    + "We keep communication simple and deliver what we promise.";
            default -> name + " is a local business" + area + " focused on good service, fair pricing "
                    + "and treating every customer well.";
        };
    }

    private static List<Map<String, Object>> starterServices(Business business) {
        return switch (group(business)) {
            case "BEAUTY" -> List.of(
                    SiteMaps.of("name", "Hair styling", "description", "Cuts, colour and styling for every occasion."),
                    SiteMaps.of("name", "Nails", "description", "Manicures and pedicures with a lasting finish."),
                    SiteMaps.of("name", "Facials and skincare", "description", "Relaxing treatments tailored to your skin."),
                    SiteMaps.of("name", "Bridal and event styling", "description", "Look your best on the big day."));
            case "TRADE" -> List.of(
                    SiteMaps.of("name", "Repairs and call-outs", "description", "Fast response when something goes wrong."),
                    SiteMaps.of("name", "Installations", "description", "Neat, compliant installation done right the first time."),
                    SiteMaps.of("name", "Maintenance", "description", "Regular checks that prevent expensive problems."),
                    SiteMaps.of("name", "Free quotes", "description", "Tell us what you need and we will give you a clear price."));
            case "FOOD" -> List.of(
                    SiteMaps.of("name", "Dine in", "description", "Fresh meals served in a welcoming space."),
                    SiteMaps.of("name", "Takeaways", "description", "Order ahead and collect when it suits you."),
                    SiteMaps.of("name", "Catering", "description", "Food for birthdays, functions and corporate events."));
            case "RETAIL" -> List.of(
                    SiteMaps.of("name", "New arrivals", "description", "The latest additions to our range."),
                    SiteMaps.of("name", "Best sellers", "description", "Customer favourites that keep selling out."),
                    SiteMaps.of("name", "Gifts and accessories", "description", "Finishing touches and thoughtful gifts."));
            case "PRO" -> List.of(
                    SiteMaps.of("name", "Consultations", "description", "A focused session to understand your situation and goals."),
                    SiteMaps.of("name", "Ongoing support", "description", "Regular guidance so you always know your next step."),
                    SiteMaps.of("name", "Reports and planning", "description", "Clear written plans you can act on."));
            case "CREATIVE" -> List.of(
                    SiteMaps.of("name", "Strategy and planning", "description", "A clear plan before any work begins."),
                    SiteMaps.of("name", "Design and build", "description", "Quality work delivered to an agreed timeline."),
                    SiteMaps.of("name", "Launch and support", "description", "Help getting live and staying on track."));
            default -> List.of(
                    SiteMaps.of("name", "Free quotes", "description", "Tell us what you need and we will give you a clear price."),
                    SiteMaps.of("name", "Quality service", "description", "Careful work and friendly communication."),
                    SiteMaps.of("name", "Support after the job", "description", "We stand behind what we do."));
        };
    }

    private static List<Map<String, Object>> starterFaq(Business business) {
        String area = business.getAreaServed() != null && !business.getAreaServed().isBlank()
                ? business.getAreaServed() : "your area";
        return List.of(
                SiteMaps.of("question", "How do I get in touch?",
                        "answer", "Message us on WhatsApp or call us. We reply as soon as we can."),
                SiteMaps.of("question", "Where do you work?",
                        "answer", "We serve customers in " + area + ". Contact us if you are unsure whether we cover you."),
                SiteMaps.of("question", "Do you give quotes?",
                        "answer", "Yes. Tell us what you need and we will give you a clear price before we start."));
    }

    private static String tagline(Business business) {
        if (business.getDescription() != null && !business.getDescription().isBlank()) {
            return clip(business.getDescription(), 240);
        }
        String area = business.getAreaServed();
        return clip(heroLine(business) + (area != null && !area.isBlank() ? " in " + area : ""), 240);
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
