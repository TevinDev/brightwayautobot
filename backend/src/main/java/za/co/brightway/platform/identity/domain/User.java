package za.co.brightway.platform.identity.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {

    public enum Status { PENDING_VERIFICATION, ACTIVE, SUSPENDED }

    @Id
    private UUID id;

    private String email;
    private String phone;
    private String fullName;
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    private Status status;

    private Instant emailVerifiedAt;
    private Instant termsAcceptedAt;
    private String termsVersion;
    private Instant createdAt;
    private Instant updatedAt;

    @Enumerated(EnumType.STRING)
    private Role role = Role.CUSTOMER;

    private String totpSecret;
    /** A new address waiting to be confirmed from that inbox. */
    private String pendingEmail;
    /** Encrypted two-step secret shown during setup, until the first code confirms it. */
    private String totpPending;

    protected User() {
    }

    public enum Role { CUSTOMER, SUPPORT, FINANCE, ADMIN }

    public Role getRole() {
        return role;
    }

    public boolean isStaff() {
        return role != Role.CUSTOMER;
    }

    /** Encrypted at rest; see TotpService. */
    public String getTotpSecret() {
        return totpSecret;
    }

    public void makeStaff(Role staffRole, String encryptedTotpSecret) {
        this.role = staffRole;
        this.totpSecret = encryptedTotpSecret;
    }

    public User(String email, String phone, String fullName, String passwordHash) {
        this.id = UUID.randomUUID();
        this.email = email.toLowerCase();
        this.phone = phone;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.status = Status.PENDING_VERIFICATION;
    }

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    /** Records consent to the terms of service and privacy policy (POPIA), with the version that was shown. */
    public void acceptTerms(String version) {
        this.termsAcceptedAt = Instant.now();
        this.termsVersion = version;
    }
    public Instant getTermsAcceptedAt() {
        return termsAcceptedAt;
    }
    public String getTermsVersion() {
        return termsVersion;
    }
    public void verifyEmail() {
        this.emailVerifiedAt = Instant.now();
        this.status = Status.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getFullName() {
        return fullName;
    }

    public Status getStatus() {
        return status;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void updatePassword(String hash) {
        this.passwordHash = hash;
    }

    public void updateProfile(String fullName, String phone) {
        this.fullName = fullName;
        this.phone = phone;
    }

    public String getPendingEmail() {
        return pendingEmail;
    }

    public void requestEmailChange(String newEmail) {
        this.pendingEmail = newEmail.toLowerCase();
    }

    public void clearPendingEmail() {
        this.pendingEmail = null;
    }

    /** Moves the confirmed pending address into place. */
    public void confirmEmailChange() {
        if (pendingEmail != null) {
            this.email = pendingEmail;
            this.pendingEmail = null;
        }
    }

    public boolean isTwoFactorEnabled() {
        return totpSecret != null;
    }

    public String getTotpPending() {
        return totpPending;
    }

    public void startTwoFactorSetup(String encryptedSecret) {
        this.totpPending = encryptedSecret;
    }

    public void enableTwoFactor() {
        this.totpSecret = totpPending;
        this.totpPending = null;
    }

    public void disableTwoFactor() {
        this.totpSecret = null;
        this.totpPending = null;
    }
}
