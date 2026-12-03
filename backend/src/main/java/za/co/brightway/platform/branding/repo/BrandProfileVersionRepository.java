package za.co.brightway.platform.branding.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.branding.domain.BrandProfileVersion;

public interface BrandProfileVersionRepository extends JpaRepository<BrandProfileVersion, UUID> {
    List<BrandProfileVersion> findByProfileIdOrderByVersionDesc(UUID profileId);
    Optional<BrandProfileVersion> findByProfileIdAndVersion(UUID profileId, int version);
}
