package za.co.brightway.platform.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

@Entity
@Table(name = "subscriptions")
public class Subscription {

    public static final String TRIAL = "TRIAL";
    public static final String ACTIVE = "ACTIVE";
    public static final String PAST_DUE = "PAST_DUE";
    public static final String EXPIRED = "EXPIRED";
    public static final String SELF_SERVE = "SELF_SERVE";
    public static final String ADMIN = "ADMIN";
    private static final ZoneId ZONE = ZoneId.of("Africa/Johannesburg");

    @Id
    private UUID id;

    private UUID businessId;
    private UUID planId;
    private UUID pendingPlanId;
    private String status;
    private long priceCents;
    private Instant startedAt;
    private Instant currentPeriodStart;
    private Instant currentPeriodEnd;
    private boolean cancelAtPeriodEnd;
    private Instant cancelledAt;
    private Instant pastDueSince;
    private Instant trialEndsAt;
    private String source;
    private Instant createdAt;

    protected Subscription() {
    }

    public Subscription(UUID businessId, UUID planId, long priceCents, Instant start, Instant end, String source) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.planId = planId;
        this.priceCents = priceCents;
        this.status = ACTIVE;
        this.startedAt = start;
        this.currentPeriodStart = start;
        this.currentPeriodEnd = end;
        this.source = source;
        this.createdAt = Instant.now();
    }

    /** A free trial of the given plan. The price is what the customer pays if they subscribe at the end. */
    public static Subscription trial(UUID businessId, UUID planId, long priceCents, Instant start, Instant end) {
        Subscription s = new Subscription(businessId, planId, priceCents, start, end, SELF_SERVE);
        s.status = TRIAL;
        s.trialEndsAt = end;
        return s;
    }

    /** One calendar month later, in South African time. */
    public static Instant oneMonthAfter(Instant start) {
        return start.atZone(ZONE).plusMonths(1).toInstant();
    }

    public void renew(Instant start, Instant end) {
        this.status = ACTIVE;
        this.currentPeriodStart = start;
        this.currentPeriodEnd = end;
        this.pastDueSince = null;
        this.cancelAtPeriodEnd = false;
    }

    public void changePlan(UUID newPlanId, long newPriceCents, Instant start, Instant end) {
        this.planId = newPlanId;
        this.pendingPlanId = null;
        this.priceCents = newPriceCents;
        renew(start, end);
    }

    public void schedulePlan(UUID nextPlanId) {
        this.pendingPlanId = nextPlanId;
    }

    public void clearScheduledPlan() {
        this.pendingPlanId = null;
    }

    public void applyScheduledPlan(long newPriceCents) {
        this.planId = this.pendingPlanId;
        this.pendingPlanId = null;
        this.priceCents = newPriceCents;
    }

    public void markPastDue(Instant now) {
        this.status = PAST_DUE;
        this.pastDueSince = now;
    }

    public void expire(Instant now) {
        this.status = EXPIRED;
        this.cancelledAt = now;
    }

    public void requestCancellation() {
        this.cancelAtPeriodEnd = true;
    }

    public void undoCancellation() {
        this.cancelAtPeriodEnd = false;
    }

    public boolean isLive() {
        return TRIAL.equals(status) || ACTIVE.equals(status) || PAST_DUE.equals(status);
    }

    public boolean isTrial() {
        return TRIAL.equals(status);
    }

    /** Live and, for a trial, not yet past its end. Used for reads so a lapsed trial never grants access. */
    public boolean isLiveAt(Instant now) {
        return isLive() && !(isTrial() && !now.isBefore(currentPeriodEnd));
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public UUID getPlanId() {
        return planId;
    }

    public UUID getPendingPlanId() {
        return pendingPlanId;
    }

    public String getStatus() {
        return status;
    }

    public long getPriceCents() {
        return priceCents;
    }

    public Instant getCurrentPeriodStart() {
        return currentPeriodStart;
    }

    public Instant getCurrentPeriodEnd() {
        return currentPeriodEnd;
    }

    public boolean isCancelAtPeriodEnd() {
        return cancelAtPeriodEnd;
    }

    public Instant getPastDueSince() {
        return pastDueSince;
    }

    public Instant getTrialEndsAt() {
        return trialEndsAt;
    }

    public String getSource() {
        return source;
    }
}
