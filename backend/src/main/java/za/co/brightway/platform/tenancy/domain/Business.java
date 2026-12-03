package za.co.brightway.platform.tenancy.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import za.co.brightway.platform.shared.error.ApiException;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "businesses")
public class Business {

    public enum Category {
        SALON, BEAUTY, PLUMBING, ELECTRICAL, CONSTRUCTION, RESTAURANT, FOOD,
        CLOTHING, RETAIL, CONSULTING, PROFESSIONAL, STARTUP, FREELANCER, OTHER
    }

    public enum Status { ACTIVE, SUSPENDED, CLOSED }

    @Id
    private UUID id;

    @NotBlank
    private String name;

    @Enumerated(EnumType.STRING)
    private Category category;

    private String description;
    private String whatsappNumber;
    private String phoneNumber;
    private String email;
    private String areaServed;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> openingHours;

    @Enumerated(EnumType.STRING)
    private Status status;

    private UUID ownerUserId;
    private Instant createdAt;
    private Instant updatedAt;

    protected Business() {
    }

    public Business(String name, Category category, UUID ownerUserId) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.category = category;
        this.ownerUserId = ownerUserId;
        this.status = Status.ACTIVE;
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

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Category getCategory() {
        return category;
    }

    public Status getStatus() {
        return status;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public String getWhatsAppNumber() {
        return whatsappNumber;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getEmail() {
        return email;
    }

    public String getAreaServed() {
        return areaServed;
    }

    public String getDescription() {
        return description;
    }

    public Map<String, Object> getOpeningHours() {
        return openingHours;
    }

    public void updateProfile(String description, String whatsappNumber, String phoneNumber,
                              String email, String areaServed, Map<String, Object> openingHours) {
        // null = leave unchanged; blank = clear the field
        if (description != null) {
            this.description = blankToNull(description);
        }
        if (whatsappNumber != null) {
            this.whatsappNumber = blankToNull(whatsappNumber);
        }
        if (phoneNumber != null) {
            this.phoneNumber = blankToNull(phoneNumber);
        }
        if (email != null) {
            this.email = blankToNull(email);
        }
        if (areaServed != null) {
            this.areaServed = blankToNull(areaServed);
        }
        if (openingHours != null) {
            this.openingHours = openingHours.isEmpty() ? null : openingHours;
        }
    }

    public void rename(String newName) {
        if (newName == null || newName.isBlank() || newName.trim().length() > 120) {
            throw ApiException.badRequest("INVALID_NAME", "Please enter a business name of up to 120 characters.");
        }
        this.name = newName.trim();
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    private static String blankToNull(String value) {
        return value.isBlank() ? null : value.trim();
    }
}
