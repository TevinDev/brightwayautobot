package za.co.brightway.platform.site.repo;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.site.domain.PublishedVersion;

public interface PublishedVersionRepository extends JpaRepository<PublishedVersion, UUID> {

    Optional<PublishedVersion> findFirstByWebsiteIdOrderByVersionDesc(UUID websiteId);

    Optional<PublishedVersion> findByWebsiteIdAndVersion(UUID websiteId, int version);
}
