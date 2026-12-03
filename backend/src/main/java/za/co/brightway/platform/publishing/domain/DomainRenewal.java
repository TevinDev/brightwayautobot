package za.co.brightway.platform.publishing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "domain_renewals")
public class DomainRenewal {

    @Id
    private UUID id;

    private UUID domainId;
    private Instant periodStart;
    private Instant periodEnd;
    private long costCents;
    private String currency;
    private String status;
    private Instant createdAt;

    protected DomainRenewal() {
    }

    public DomainRenewal(UUID domainId, Instant periodStart, Instant periodEnd, long costCents) {
        this.id = UUID.randomUUID();
        this.domainId = domainId;
        this.periodStart = periodStart;
        this.periodEnd = periodEnd;
        this.costCents = costCents;
        this.currency = "ZAR";
        this.status = "PENDING";
        this.createdAt = Instant.now();
    }

    public long getCostCents() {
        return costCents;
    }

    public String getStatus() {
        return status;
    }
}
