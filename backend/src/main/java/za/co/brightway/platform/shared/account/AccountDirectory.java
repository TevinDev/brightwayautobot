package za.co.brightway.platform.shared.account;

import java.util.Optional;
import java.util.UUID;

/**
 * Minimal view of user accounts for feature modules that must not depend on identity.
 * Implemented by the identity module.
 */
public interface AccountDirectory {

    /** True when the password is the user's current password. Counts towards sign-in lockout on failure. */
    boolean passwordMatches(UUID userId, String password);

    Optional<String> emailOf(UUID userId);
}
