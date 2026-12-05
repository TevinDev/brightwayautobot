package za.co.brightway.platform.publishing.registrar;

import java.time.Instant;

/**
 * Domain registrar integration. Provider-agnostic: a reseller adapter implements this interface.
 * The customer is always the registrant: their details go to the registry, not Brightway's.
 *
 * <p>{@link #register} may be called again for the same domain after a failure, because a registration is
 * retried when the registrar was unreachable after the customer had paid. An adapter must therefore treat
 * "this domain is already registered to us under this reseller account" as success and return its details.
 */
public interface RegistrarPort {

    /** Short provider name stored in the transaction trail. */
    String providerName();

    /** True for the development mock. Surfaced in the API so the UI can show a "Test mode" badge. */
    boolean isTestMode();

    /** Availability and the WHOLESALE price (what the registrar charges Brightway) for the first year. */
    Availability check(String domain);

    Registration register(RegistrationRequest request);

    record Availability(boolean available, long priceCents, String currency) {
    }

    /** The legal owner of the domain. Registries require every field. */
    record Contact(String name, String email, String phone, String address, String city, String province,
                   String postalCode, String country) {
    }

    record RegistrationRequest(String domain, Contact registrant, int years) {
    }

    record Registration(String reference, Instant expiresAt) {
    }
}
