package za.co.brightway.platform.publishing.registrar;

import java.time.Instant;

/**
 * Domain registrar integration. Provider-agnostic: a reseller adapter implements this interface.
 * The customer is always the registrant: their name and email go to the registry, not Brightway's.
 */
public interface RegistrarPort {

    /** Short provider name stored in the transaction trail. */
    String providerName();

    /** True for the development mock. Surfaced in the API so the UI can show a "Test mode" badge. */
    boolean isTestMode();

    Availability check(String domain);

    Registration register(RegistrationRequest request);

    record Availability(boolean available, long priceCents, String currency) {
    }

    record RegistrationRequest(String domain, String registrantName, String registrantEmail, int years) {
    }

    record Registration(String reference, Instant expiresAt) {
    }
}
