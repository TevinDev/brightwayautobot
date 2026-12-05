package za.co.brightway.platform.branding.ai;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Daily cost guard: a per-account cap and a platform-wide cap on AI calls (UTC day).
 * The cap is per account (the owner), not per website, so adding websites does not add AI tries.
 * Counters are in memory, so they reset on restart and are per instance. If you run
 * several instances, move this to the database or Redis.
 */
@Component
public class AiUsageLimiter {

    private final int perAccountPerDay;
    private final int globalPerDay;
    private final ConcurrentHashMap<UUID, AtomicInteger> perAccount = new ConcurrentHashMap<>();
    private final AtomicInteger global = new AtomicInteger();
    private volatile LocalDate day = today();

    public AiUsageLimiter(@Value("${brightway.ai.daily-limit-per-account:5}") int perAccountPerDay,
                          @Value("${brightway.ai.global-daily-limit:500}") int globalPerDay) {
        this.perAccountPerDay = perAccountPerDay;
        this.globalPerDay = globalPerDay;
    }

    /** Reserves one AI call for the account. Returns false when either cap is reached. */
    public boolean tryAcquire(UUID accountId) {
        rollOver();
        if (global.incrementAndGet() > globalPerDay) {
            global.decrementAndGet();
            return false;
        }
        AtomicInteger used = perAccount.computeIfAbsent(accountId, k -> new AtomicInteger());
        if (used.incrementAndGet() > perAccountPerDay) {
            used.decrementAndGet();
            global.decrementAndGet();
            return false;
        }
        return true;
    }

    /** Gives back a reservation when the provider call failed (no tokens were billed). */
    public void release(UUID accountId) {
        AtomicInteger used = perAccount.get(accountId);
        if (used != null && used.get() > 0) {
            used.decrementAndGet();
            global.decrementAndGet();
        }
    }

    public int remaining(UUID accountId) {
        rollOver();
        AtomicInteger used = perAccount.get(accountId);
        return Math.max(0, perAccountPerDay - (used == null ? 0 : used.get()));
    }

    private synchronized void rollOver() {
        LocalDate now = today();
        if (!now.equals(day)) {
            day = now;
            perAccount.clear();
            global.set(0);
        }
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }
}
