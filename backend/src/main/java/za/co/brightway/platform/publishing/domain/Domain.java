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
    /** Reserved for a customer who is paying. Not registered yet. */
    public static final String AWAITING_PAYMENT = "AWAITING_PAYMENT";
    /** Paid. The registrar call is pending or being retried. */
    public static final String REGISTERING = "REGISTERING";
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
    private String registrantPhone;
    private String registrantAddress;
    private String registrantCity;
    private String registrantProvince;
    private String registrantPostalCode;
    private String registrantCountry;
    private Long priceCents;
    private int registerAttempts;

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

    /** A domain the customer has chosen and is about to pay for. Nothing is registered yet. */
    public static Domain awaitingPayment(UUID businessId, UUID websiteId, String domain, long priceCents,
                                         String name, String email, String phone, String address, String city,
                                         String province, String postalCode, String country) {
        Domain d = new Domain();
        d.id = UUID.randomUUID();
        d.businessId = businessId;
        d.websiteId = websiteId;
        d.domain = domain;
        d.origin = PURCHASED;
        d.status = AWAITING_PAYMENT;
        d.priceCents = priceCents;
        d.registrantName = name;
        d.registrantEmail = email;
        d.registrantPhone = phone;
        d.registrantAddress = address;
        d.registrantCity = city;
        d.registrantProvince = province;
        d.registrantPostalCode = postalCode;
        d.registrantCountry = country;
        d.createdAt = Instant.now();
        return d;
    }

    /** Payment arrived. The registrar still has to be called. */
    public void markPaid() {
        this.status = REGISTERING;
        this.failureReason = null;
    }

    /** The customer's payment failed or the purchase was abandoned: free the name again. */
    public void release(String reason) {
        this.status = REMOVED;
        this.failureReason = reason;
    }

    public void recordRegistrationFailure(String reason) {
        this.failureReason = reason;
    }

    public void markRegistered(String registrarRef, Instant expiresAt) {
        this.status = ACTIVE;
        this.registrarRef = registrarRef;
        this.expiresAt = expiresAt;
        this.verifiedAt = Instant.now();
        this.failureReason = null;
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

    /** Uses this domain for the customer's website. */
    public void linkToWebsite(UUID websiteId) {
        this.websiteId = websiteId;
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

    public String getRegistrantPhone() {
        return registrantPhone;
    }

    public String getRegistrantAddress() {
        return registrantAddress;
    }

    public String getRegistrantCity() {
        return registrantCity;
    }

    public String getRegistrantProvince() {
        return registrantProvince;
    }

    public String getRegistrantPostalCode() {
        return registrantPostalCode;
    }

    public String getRegistrantCountry() {
        return registrantCountry;
    }

    public Long getPriceCents() {
        return priceCents;
    }

    public int getRegisterAttempts() {
        return registerAttempts;
    }
}
