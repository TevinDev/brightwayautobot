package za.co.brightway.platform.site.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Immutable snapshot of a website at publish time. Never edited after insert. */
@Entity
@Table(name = "website_published_versions")
public class PublishedVersion {

    @Id
    private UUID id;

    private UUID websiteId;
    private int version;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> snapshot;

    private Instant publishedAt;

    protected PublishedVersion() {
    }

    public PublishedVersion(UUID websiteId, int version, Map<String, Object> snapshot) {
        this.id = UUID.randomUUID();
        this.websiteId = websiteId;
        this.version = version;
        this.snapshot = snapshot;
        this.publishedAt = Instant.now();
    }

    public int getVersion() {
        return version;
    }

    public Map<String, Object> getSnapshot() {
        return snapshot;
    }
}
