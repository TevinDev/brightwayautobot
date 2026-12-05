package za.co.brightway.platform.support.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** A help request (ticket) from a customer to the Brightway team. */
@Entity
@Table(name = "support_requests")
public class SupportRequest {

    /** Waiting for the Brightway team. */
    public static final String OPEN = "OPEN";
    /** The team has replied or is working on it. */
    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String RESOLVED = "RESOLVED";
    public static final Set<String> STATUSES = Set.of(OPEN, IN_PROGRESS, RESOLVED);

    @Id
    private UUID id;
    private UUID businessId;
    private UUID userId;
    private String subject;
    private String status;
    private UUID assignedTo;
    private Instant createdAt;
    private Instant updatedAt;
    /** Written only by SupportService.markSeen, so opening a request never reorders the list. */
    @jakarta.persistence.Column(insertable = false, updatable = false)
    private Instant customerSeenAt;

    protected SupportRequest() {
    }

    public SupportRequest(UUID businessId, UUID userId, String subject) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.userId = userId;
        this.subject = subject;
        this.status = OPEN;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void setStatus(String status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }

    public void assignTo(UUID staffUserId) {
        this.assignedTo = staffUserId;
    }

    public void touch() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getSubject() {
        return subject;
    }

    public String getStatus() {
        return status;
    }

    public UUID getAssignedTo() {
        return assignedTo;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCustomerSeenAt() {
        return customerSeenAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
