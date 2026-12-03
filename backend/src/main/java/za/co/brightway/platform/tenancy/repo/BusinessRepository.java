package za.co.brightway.platform.tenancy.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.tenancy.domain.Business;

public interface BusinessRepository extends JpaRepository<Business, UUID> {

    List<Business> findByOwnerUserId(UUID ownerUserId);

    Optional<Business> findByNameIgnoreCaseAndOwnerUserId(String name, UUID ownerUserId);
}
