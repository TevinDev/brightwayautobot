package za.co.brightway.platform.identity.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.identity.auth.LoginAttempts;
import za.co.brightway.platform.identity.domain.User;
import za.co.brightway.platform.identity.repo.UserRepository;
import za.co.brightway.platform.shared.account.AccountDirectory;

/** Identity's answer to AccountDirectory. Password checks share the sign-in lockout, keyed by email. */
@Service
public class IdentityAccountDirectory implements AccountDirectory {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final LoginAttempts attempts;

    public IdentityAccountDirectory(UserRepository users, PasswordEncoder encoder, LoginAttempts attempts) {
        this.users = users;
        this.encoder = encoder;
        this.attempts = attempts;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean passwordMatches(UUID userId, String password) {
        User user = users.findById(userId).orElse(null);
        if (user == null || password == null) {
            return false;
        }
        String key = user.getEmail().toLowerCase().trim();
        Instant now = Instant.now();
        attempts.ensureNotLocked(key, now);
        if (encoder.matches(password, user.getPasswordHash())) {
            attempts.success(key);
            return true;
        }
        attempts.failure(key, now);
        return false;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> emailOf(UUID userId) {
        return users.findById(userId).map(User::getEmail);
    }
}
