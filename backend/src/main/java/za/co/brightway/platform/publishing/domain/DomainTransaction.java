package za.co.brightway.platform.publishing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Audit trail of everything done to a domain. Provider secrets are never stored here. */
@Entity
@Table(name = "domain_transactions")
public class DomainTransaction {

    @Id
    private UUID id;

    private UUID domainId;
    private UUID businessId;
    private String type;
    private String provider;
    private String status;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> detail;

    private Instant createdAt;

    protected DomainTransaction() {
    }

    public DomainTransaction(UUID domainId, UUID businessId, String type, String provider, String status,
                             Map<String, Object> detail) {
        this.id = UUID.randomUUID();
        this.domainId = domainId;
        this.businessId = businessId;
        this.type = type;
        this.provider = provider;
        this.status = status;
        this.detail = detail;
        this.createdAt = Instant.now();
    }

    public String getType() {
        return type;
    }

    public String getStatus() {
        return status;
    }
}
