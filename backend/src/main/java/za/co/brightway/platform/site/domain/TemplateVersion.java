package za.co.brightway.platform.site.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "template_versions")
public class TemplateVersion {

    @Id
    private UUID id;

    private UUID templateId;
    private int version;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<Map<String, Object>> layout;

    private Instant createdAt;

    protected TemplateVersion() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getTemplateId() {
        return templateId;
    }

    public int getVersion() {
        return version;
    }

    public List<Map<String, Object>> getLayout() {
        return layout;
    }
}
