package za.co.brightway.platform.branding.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "assets")
public class Asset {

    @Id
    private UUID id;

    private UUID businessId;
    private String storageKey;
    private String originalFilename;
    private String mime;
    private long sizeBytes;
    private String checksum;
    private Instant createdAt;

    protected Asset() {
    }

    public Asset(UUID businessId, String storageKey, String originalFilename, String mime,
                 long sizeBytes, String checksum) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.storageKey = storageKey;
        this.originalFilename = originalFilename;
        this.mime = mime;
        this.sizeBytes = sizeBytes;
        this.checksum = checksum;
    }

    @PrePersist
    void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getMime() {
        return mime;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }
}
