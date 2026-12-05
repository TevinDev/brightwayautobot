package za.co.brightway.platform.billing.service;

import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * One permanent bank transfer reference per customer account, for example BW-K7M2QX9P. The same reference is used
 * for every EFT the customer makes (plans and domains, on all their websites), so they can save it once in their
 * banking app. Staff look it up in Admin > Payments when money arrives and confirm the matching payment.
 */
@Service
public class CustomerReferences {

    /** No 0/O/1/I so a reference read off a statement or typed on a phone is not misread. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcTemplate jdbc;

    public CustomerReferences(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** The reference of the account that owns this business. Created the first time it is needed. */
    @Transactional
    public String forBusiness(UUID businessId) {
        for (int attempt = 0; attempt < 5; attempt++) {
            List<String> existing = jdbc.queryForList("""
                    SELECT r.reference FROM customer_payment_references r
                    JOIN businesses b ON b.owner_user_id = r.owner_user_id WHERE b.id = ?
                    """, String.class, businessId);
            if (!existing.isEmpty()) {
                return existing.get(0);
            }
            // DO NOTHING covers both races: another request created this account's reference first, or the random
            // reference already belongs to someone else. Either way the next loop reads or retries.
            jdbc.update("""
                    INSERT INTO customer_payment_references (owner_user_id, reference)
                    SELECT owner_user_id, ? FROM businesses WHERE id = ?
                    ON CONFLICT DO NOTHING
                    """, newReference(), businessId);
        }
        throw new IllegalStateException("Could not create a payment reference for business " + businessId);
    }

    static String newReference() {
        StringBuilder ref = new StringBuilder("BW-");
        for (int i = 0; i < 8; i++) {
            ref.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return ref.toString();
    }
}
