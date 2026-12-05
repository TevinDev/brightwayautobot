package za.co.brightway.platform.site.ai;

import java.util.List;
import java.util.Map;

/**
 * Port for a text-generation model that writes the words of a website from what the owner told us.
 * Adapters return UNTRUSTED text. {@code AiSiteDraftService} trims it and runs it through
 * {@code SectionContentValidator} before anything is shown to the owner or saved.
 */
public interface AiSitePort {

    /**
     * What the model is told. Every value is already cleaned and length-limited by the caller.
     * {@code services} are the owner's own service names (may be empty).
     */
    record SiteBrief(String name, String category, String description, String areaServed, String tone,
                     List<String> services, String audience, String different, String prompt,
                     List<String> sections) {
    }

    /** True when a real provider is configured. */
    boolean enabled();

    /**
     * Writes content for the requested sections.
     *
     * @return raw content keyed by section type name (for example "HERO", "SERVICES"); only keys listed in
     *         {@code brief.sections()} are used
     * @throws AiUnavailableException on timeouts, quota errors or unusable responses
     */
    Map<String, Map<String, Object>> write(SiteBrief brief);

    class AiUnavailableException extends RuntimeException {
        public AiUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }

        public AiUnavailableException(String message) {
            super(message);
        }
    }
}
