package za.co.brightway.platform.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "subscription_plans")
public class Plan {

    @Id
    private UUID id;

    private String code;
    private String name;
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> features;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> highlights;

    private int sortOrder;
    private boolean active;
    private Instant createdAt;

    protected Plan() {
    }

    public void update(String name, String description, Map<String, Object> features, List<String> highlights,
                       Boolean active, Integer sortOrder) {
        if (name != null) {
            this.name = name;
        }
        if (description != null) {
            this.description = description;
        }
        if (features != null) {
            this.features = new LinkedHashMap<>(features);
        }
        if (highlights != null) {
            this.highlights = List.copyOf(highlights);
        }
        if (active != null) {
            this.active = active;
        }
        if (sortOrder != null) {
            this.sortOrder = sortOrder;
        }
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

    public String getDescription() {
        return description;
    }

    public Map<String, Object> getFeatures() {
        return features;
    }

    public List<String> getHighlights() {
        return highlights;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isActive() {
        return active;
    }
}
