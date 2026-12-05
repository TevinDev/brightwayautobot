package za.co.brightway.platform.site.repo;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.site.domain.AiSiteDraft;

public interface AiSiteDraftRepository extends JpaRepository<AiSiteDraft, UUID> {

    long countByBusinessIdAndCreatedAtGreaterThanEqual(UUID businessId, Instant since);

    long countByCreatedAtGreaterThanEqual(Instant since);
}
