package za.co.brightway.platform.site.repo;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.site.domain.Website;

public interface WebsiteRepository extends JpaRepository<Website, UUID> {

    Optional<Website> findByBusinessId(UUID businessId);

    Optional<Website> findBySubdomain(String subdomain);

    boolean existsBySubdomain(String subdomain);
}
