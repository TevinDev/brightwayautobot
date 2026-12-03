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
    private Instant createdAt;
    private Instant updatedAt;

    protected User() {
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
}
