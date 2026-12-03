package za.co.brightway.platform.tenancy.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "business_members")
public class BusinessMember {

    public enum Role { OWNER, EDITOR, VIEWER }

    @Id
    private UUID id;

    private UUID businessId;
    private UUID userId;

    @Enumerated(EnumType.STRING)
    private Role role;

    private Instant createdAt;

    protected BusinessMember() {
    }

    @jakarta.persistence.PrePersist
    void prePersist() {
        this.createdAt = java.time.Instant.now();
    }

    public BusinessMember(UUID businessId, UUID userId, Role role) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.userId = userId;
        this.role = role;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public UUID getUserId() {
        return userId;
    }

    public Role getRole() {
        return role;
    }
}
