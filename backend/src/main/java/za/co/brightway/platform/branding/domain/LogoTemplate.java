package za.co.brightway.platform.branding.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "logo_templates")
public class LogoTemplate {

    @Id
    private UUID id;

    private String code;
    private String name;
    private String categories; // comma-separated, or ALL
    private String structure;
    private String svgTemplate;

    @jakarta.persistence.Column(name = "is_active")
    private boolean active;

    protected LogoTemplate() {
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

    public String getStructure() {
        return structure;
    }

    public String getSvgTemplate() {
        return svgTemplate;
    }

    public boolean isActive() {
        return active;
    }

    public boolean appliesTo(String category) {
        if (categories == null || categories.isBlank() || "ALL".equals(categories)) {
            return true;
        }
        for (String c : categories.split(",")) {
            if (c.trim().equalsIgnoreCase(category)) {
                return true;
            }
        }
        return false;
    }
}
