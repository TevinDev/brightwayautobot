package za.co.brightway.platform.enquiries.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** A message a visitor sent through the contact form on a published website. */
@Entity
@Table(name = "enquiries")
public class Enquiry {

    public static final String NEW = "NEW";
    public static final String READ = "READ";
    public static final String REPLIED = "REPLIED";
    public static final Set<String> STATUSES = Set.of(NEW, READ, REPLIED);

    @Id
    private UUID id;
    private UUID businessId;
    private UUID websiteId;
    private String name;
    private String contact;
    private String message;
    private String status;
    private Instant createdAt;

    protected Enquiry() {
    }

    public Enquiry(UUID businessId, UUID websiteId, String name, String contact, String message) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.websiteId = websiteId;
        this.name = name;
        this.contact = contact;
        this.message = message;
        this.status = NEW;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public String getName() {
        return name;
    }

    public String getContact() {
        return contact;
    }

    public String getMessage() {
        return message;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
