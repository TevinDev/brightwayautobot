package za.co.brightway.platform.identity.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import za.co.brightway.platform.shared.error.ApiException;

/**
 * Per-account lockout: 5 failed sign-ins within 15 minutes lock the account for 15 minutes.
 * In memory, so it is per backend instance; move to the shared store before running several instances.
 */
@Component
public class LoginAttempts {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final Duration LOCK = Duration.ofMinutes(15);

    private record State(int failures, Instant windowStart, Instant lockedUntil) {
    }

    private final Map<String, State> states = new ConcurrentHashMap<>();

    public void ensureNotLocked(String key, Instant now) {
        State s = states.get(key);
        if (s != null && s.lockedUntil() != null && now.isBefore(s.lockedUntil())) {
            throw ApiException.tooManyRequests(
                    "Too many attempts. Please wait 15 minutes, or reset your password.");
        }
    }

    public void failure(String key, Instant now) {
        states.compute(key, (k, s) -> {
            if (s == null || now.isAfter(s.windowStart().plus(WINDOW))) {
                return new State(1, now, null);
            }
            int failures = s.failures() + 1;
            return new State(failures, s.windowStart(), failures >= MAX_FAILURES ? now.plus(LOCK) : null);
        });
        if (states.size() > 50_000) {
            states.entrySet().removeIf(e -> now.isAfter(e.getValue().windowStart().plus(WINDOW))
                    && (e.getValue().lockedUntil() == null || now.isAfter(e.getValue().lockedUntil())));
        }
    }

    public void success(String key) {
        states.remove(key);
    }
}
