package za.co.brightway.platform.branding.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "brand_profile_versions")
public class BrandProfileVersion {

    @Id
    private UUID id;

    private UUID profileId;
    private int version;
    private UUID createdBy;
    private Instant createdAt;

    @JdbcTypeCode(SqlTypes.JSON)
    private BrandProfile.BrandProfileVersionSnap snapshot;

    protected BrandProfileVersion() {
    }

    public BrandProfileVersion(UUID profileId, int version, BrandProfile.BrandProfileVersionSnap snapshot,
                               UUID createdBy) {
        this.id = UUID.randomUUID();
        this.profileId = profileId;
        this.version = version;
        this.snapshot = snapshot;
        this.createdBy = createdBy;
    }

    @PrePersist
    void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public UUID getProfileId() {
        return profileId;
    }

    public int getVersion() {
        return version;
    }

    public BrandProfile.BrandProfileVersionSnap getSnapshot() {
        return snapshot;
    }

    public java.time.Instant getCreatedAt() {
        return createdAt;
    }
}
