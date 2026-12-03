package za.co.brightway.platform.publishing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "domains")
public class Domain {

    public static final String CONNECTED = "CONNECTED";
    public static final String PURCHASED = "PURCHASED";
    public static final String PENDING = "PENDING_VERIFICATION";
    public static final String ACTIVE = "ACTIVE";
    public static final String FAILED = "FAILED";
    public static final String REMOVED = "REMOVED";

    @Id
    private UUID id;

    private UUID businessId;
    private UUID websiteId;
    private String domain;
    private String origin;
    private String status;
    private String verificationToken;
    private String registrarRef;
    private String registrantName;
    private String registrantEmail;
    private Instant verifiedAt;
    private Instant expiresAt;
    private Instant lastCheckedAt;
    private String failureReason;
    private Instant createdAt;

    protected Domain() {
    }

    public static Domain connected(UUID businessId, UUID websiteId, String domain, String token) {
        Domain d = new Domain();
        d.id = UUID.randomUUID();
        d.businessId = businessId;
        d.websiteId = websiteId;
        d.domain = domain;
        d.origin = CONNECTED;
        d.status = PENDING;
        d.verificationToken = token;
        d.createdAt = Instant.now();
        return d;
    }

    public static Domain purchased(UUID businessId, UUID websiteId, String domain, String registrarRef,
                                   String registrantName, String registrantEmail, Instant expiresAt) {
        Domain d = new Domain();
        d.id = UUID.randomUUID();
        d.businessId = businessId;
        d.websiteId = websiteId;
        d.domain = domain;
        d.origin = PURCHASED;
        d.status = ACTIVE;
        d.registrarRef = registrarRef;
        d.registrantName = registrantName;
        d.registrantEmail = registrantEmail;
        d.expiresAt = expiresAt;
        d.verifiedAt = Instant.now();
        d.createdAt = d.verifiedAt;
        return d;
    }

    public void markVerified() {
        this.status = ACTIVE;
        this.verifiedAt = Instant.now();
        this.lastCheckedAt = this.verifiedAt;
        this.failureReason = null;
    }

    public void markStillWaiting(String reason, boolean expired) {
        this.status = expired ? FAILED : PENDING;
        this.lastCheckedAt = Instant.now();
        this.failureReason = reason;
    }

    public void markRemoved() {
        this.status = REMOVED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public UUID getWebsiteId() {
        return websiteId;
    }

    public String getDomain() {
        return domain;
    }

    public String getOrigin() {
        return origin;
    }

    public String getStatus() {
        return status;
    }

    public String getVerificationToken() {
        return verificationToken;
    }

    public String getRegistrarRef() {
        return registrarRef;
    }

    public String getRegistrantName() {
        return registrantName;
    }

    public String getRegistrantEmail() {
        return registrantEmail;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getLastCheckedAt() {
        return lastCheckedAt;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
