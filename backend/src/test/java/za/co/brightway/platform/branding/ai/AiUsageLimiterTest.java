package za.co.brightway.platform.branding.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class AiUsageLimiterTest {

    @Test
    void capIsPerAccount_soMoreWebsitesDoNotAddTries() {
        AiUsageLimiter limiter = new AiUsageLimiter(3, 100);
        UUID account = UUID.randomUUID();

        // The same account asks three times (for any number of its websites), then is stopped
        assertThat(limiter.tryAcquire(account)).isTrue();
        assertThat(limiter.tryAcquire(account)).isTrue();
        assertThat(limiter.tryAcquire(account)).isTrue();
        assertThat(limiter.tryAcquire(account)).isFalse();
        assertThat(limiter.remaining(account)).isZero();

        // Other accounts are unaffected
        assertThat(limiter.tryAcquire(UUID.randomUUID())).isTrue();
    }

    @Test
    void platformWideCapStopsEveryone() {
        AiUsageLimiter limiter = new AiUsageLimiter(5, 2);
        assertThat(limiter.tryAcquire(UUID.randomUUID())).isTrue();
        assertThat(limiter.tryAcquire(UUID.randomUUID())).isTrue();
        assertThat(limiter.tryAcquire(UUID.randomUUID())).isFalse();
    }

    @Test
    void failedCallsGiveTheTryBack() {
        AiUsageLimiter limiter = new AiUsageLimiter(1, 10);
        UUID account = UUID.randomUUID();
        assertThat(limiter.tryAcquire(account)).isTrue();
        limiter.release(account);
        assertThat(limiter.remaining(account)).isEqualTo(1);
        assertThat(limiter.tryAcquire(account)).isTrue();
    }
}
