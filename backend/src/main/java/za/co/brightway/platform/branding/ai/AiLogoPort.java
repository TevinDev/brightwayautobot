package za.co.brightway.platform.branding.ai;

import java.util.List;

/**
 * Port for a text-generation model that drafts logo SVGs from a business brief.
 * Adapters return raw, UNTRUSTED SVG strings; {@link AiSvgValidator} must vet each one
 * before it is shown to a user or stored.
 */
public interface AiLogoPort {

    /** What the model is told about the business. Values are already length-limited and cleaned. */
    /** idea: what the owner typed about the logo they want (may be blank). */
    record LogoBrief(String name, String category, String description, String areaServed,
                     String primary, String secondary, String accent, String ink,
                     String fontFamily, String idea) {
    }

    /** True when a real provider is configured. */
    boolean enabled();

    /**
     * Asks the model for up to {@code count} distinct SVG logos.
     *
     * @throws AiUnavailableException on timeouts, quota errors, or unusable responses
     */
    List<String> generate(LogoBrief brief, int count);

    class AiUnavailableException extends RuntimeException {
        public AiUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }

        public AiUnavailableException(String message) {
            super(message);
        }
    }
}
