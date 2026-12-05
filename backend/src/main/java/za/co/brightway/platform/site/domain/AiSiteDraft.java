package za.co.brightway.platform.site.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A record that a business used one AI website draft. Only counted, never read back. */
@Entity
@Table(name = "ai_site_drafts")
public class AiSiteDraft {

    @Id
    private UUID id;
    private UUID businessId;
    private Instant createdAt;

    protected AiSiteDraft() {
    }

    public AiSiteDraft(UUID businessId) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
