package za.co.brightway.platform.site.domain;

/** Reusable website sections. Facts (phone, hours, address) come from the business profile. */
public enum SectionType {
    HERO, ABOUT, SERVICES, GALLERY, HOURS, LOCATION, CONTACT, WHATSAPP_CTA,
    /** Customer reviews. Part of the plans with extra sections. */
    TESTIMONIALS,
    /** Questions and answers. Part of the plans with extra sections. */
    FAQ,
    /** A row of figures the owner chooses to show, e.g. "10+ years in business". Never filled in by the system. */
    STATS,
    /** Numbered steps: how the owner works with a customer. */
    PROCESS,
    /** Reasons to choose the business. */
    WHY_US;

    /** Sections that only plans with the "extra sections" feature show on the live website. */
    public boolean isExtra() {
        return this == GALLERY || this == TESTIMONIALS || this == FAQ;
    }
}
