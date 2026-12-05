package za.co.brightway.platform.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A request for money and its outcome. No card details are ever stored here. */
@Entity
@Table(name = "payments")
public class Payment {

    public static final String SUBSCRIPTION = "SUBSCRIPTION";
    public static final String DOMAIN = "DOMAIN";
    public static final String PROVIDER = "PROVIDER";
    public static final String MANUAL_EFT = "MANUAL_EFT";
    public static final String PENDING = "PENDING";
    public static final String PAID = "PAID";
    public static final String FAILED = "FAILED";

    @Id
    private UUID id;

    private UUID businessId;
    private String purpose;
    private UUID planId;
    private UUID subscriptionId;
    private UUID domainId;
    private long amountCents;
    private String currency;
    private String method;
    private String provider;
    private String providerRef;
    private String checkoutUrl;
    private String status;
    private String description;
    private String idempotencyKey;
    private String failureReason;
    private Instant paidAt;
    private UUID reconciledBy;
    private Instant createdAt;
    /** The customer's permanent bank transfer reference, shown for EFT payments. */
    private String customerReference;

    protected Payment() {
    }

    public Payment(UUID businessId, String purpose, long amountCents, String method, String provider,
                   String description) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.purpose = purpose;
        this.amountCents = amountCents;
        this.currency = "ZAR";
        this.method = method;
        this.provider = provider;
        this.description = description;
        this.status = PENDING;
        this.createdAt = Instant.now();
    }

    public Payment forPlan(UUID plan) {
        this.planId = plan;
        return this;
    }

    public Payment forDomain(UUID domain) {
        this.domainId = domain;
        return this;
    }

    public Payment withIdempotencyKey(String key) {
        this.idempotencyKey = key;
        return this;
    }

    public void attachCheckout(String ref, String url) {
        this.providerRef = ref;
        this.checkoutUrl = url;
    }

    public Payment withCustomerReference(String reference) {
        this.customerReference = reference;
        return this;
    }

    public String getCustomerReference() {
        return customerReference;
    }

    public void attachSubscription(UUID subscription) {
        this.subscriptionId = subscription;
    }

    public void markPaid(Instant now, UUID reconciledByUser) {
        this.status = PAID;
        this.paidAt = now;
        this.reconciledBy = reconciledByUser;
    }

    public void markFailed(String reason) {
        this.status = FAILED;
        this.failureReason = reason;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public String getPurpose() {
        return purpose;
    }

    public UUID getPlanId() {
        return planId;
    }

    public UUID getSubscriptionId() {
        return subscriptionId;
    }

    public UUID getDomainId() {
        return domainId;
    }

    public long getAmountCents() {
        return amountCents;
    }

    public String getCurrency() {
        return currency;
    }

    public String getMethod() {
        return method;
    }

    public String getProvider() {
        return provider;
    }

    public String getProviderRef() {
        return providerRef;
    }

    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    public String getStatus() {
        return status;
    }

    public String getDescription() {
        return description;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
