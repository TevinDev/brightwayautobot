package za.co.brightway.platform.shared.payment;

import java.util.UUID;

/**
 * Published by billing when a payment reaches a final result. Other modules listen for it, so they never
 * need to depend on billing. {@code domainId} is set for domain purchases and is null otherwise.
 */
public record PaymentSettled(UUID paymentId, UUID businessId, String purpose, UUID domainId, boolean paid,
                             String reason) {

    public static final String DOMAIN = "DOMAIN";
}
