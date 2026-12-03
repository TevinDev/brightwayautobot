package za.co.brightway.platform.branding.repo;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.branding.domain.Asset;

public interface AssetRepository extends JpaRepository<Asset, UUID> {
    List<Asset> findByBusinessId(UUID businessId);
}
