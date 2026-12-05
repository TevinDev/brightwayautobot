package za.co.brightway.platform.site.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "websites")
public class Website {

    public static final String DRAFT = "DRAFT";
    public static final String PUBLISHED = "PUBLISHED";

    @Id
    private UUID id;

    private UUID businessId;
    private UUID templateVersionId;
    private String subdomain;
    private String status;
    private Integer publishedVersion;
    private Instant publishedAt;
    private Instant suspendedAt;
    private String suspendedReason;
    private Instant createdAt;
    private Instant updatedAt;

    protected Website() {
    }

    public boolean isSuspended() {
        return suspendedAt != null;
    }

    public String getSuspendedReason() {
        return suspendedReason;
    }

    public void suspend(String reason) {
        this.suspendedAt = Instant.now();
        this.suspendedReason = reason;
    }

    public void reinstate() {
        this.suspendedAt = null;
        this.suspendedReason = null;
    }

    public Website(UUID businessId, UUID templateVersionId, String subdomain) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.templateVersionId = templateVersionId;
        this.subdomain = subdomain;
        this.status = DRAFT;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void touch() {
        this.updatedAt = Instant.now();
    }

    public void changeAddress(String newSubdomain) {
        this.subdomain = newSubdomain;
        touch();
    }

    public void publish(int version) {
        this.status = PUBLISHED;
        this.publishedVersion = version;
        this.publishedAt = Instant.now();
    }

    public void unpublish() {
        this.status = DRAFT;
        touch();
    }

    /** Switches to another look. The owner's words and pictures are carried over by the caller. */
    public void changeTemplateVersion(UUID newTemplateVersionId) {
        this.templateVersionId = newTemplateVersionId;
        touch();
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public UUID getTemplateVersionId() {
        return templateVersionId;
    }

    public String getSubdomain() {
        return subdomain;
    }

    public String getStatus() {
        return status;
    }

    public Integer getPublishedVersion() {
        return publishedVersion;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
