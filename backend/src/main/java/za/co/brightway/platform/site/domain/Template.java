package za.co.brightway.platform.site.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

@Entity
@Table(name = "templates")
public class Template {

    @Id
    private UUID id;

    private String code;
    private String name;
    private String categories;
    private boolean active;
    private String tier;
    private Instant createdAt;

    protected Template() {
    }

    public Template(String code, String name, String categories) {
        this.id = UUID.randomUUID();
        this.code = code;
        this.name = name;
        this.categories = categories;
        this.active = true;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getCategories() {
        return categories;
    }

    public boolean isActive() {
        return active;
    }

    public DesignTier getTier() {
        return DesignTier.of(tier);
    }

    public boolean appliesTo(String category) {
        return Arrays.stream(categories.split(","))
                .map(String::trim)
                .anyMatch(c -> c.equalsIgnoreCase(category));
    }
}
