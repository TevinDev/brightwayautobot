package za.co.brightway.platform.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One dated price for a plan. Rows are only ever added, never edited. */
@Entity
@Table(name = "plan_prices")
public class PlanPrice {

    @Id
    private UUID id;

    private UUID planId;
    private long priceCents;
    private String currency;
    private Instant effectiveFrom;
    private UUID createdBy;
    private Instant createdAt;

    protected PlanPrice() {
    }

    public PlanPrice(UUID planId, long priceCents, Instant effectiveFrom, UUID createdBy) {
        this.id = UUID.randomUUID();
        this.planId = planId;
        this.priceCents = priceCents;
        this.currency = "ZAR";
        this.effectiveFrom = effectiveFrom;
        this.createdBy = createdBy;
        this.createdAt = Instant.now();
    }

    public UUID getPlanId() {
        return planId;
    }

    public long getPriceCents() {
        return priceCents;
    }

    public Instant getEffectiveFrom() {
        return effectiveFrom;
    }
}
