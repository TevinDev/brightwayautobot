package za.co.brightway.platform.publishing.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.publishing.domain.Domain;

public interface DomainRepository extends JpaRepository<Domain, UUID> {

    List<Domain> findByBusinessIdAndStatusNotOrderByCreatedAtDesc(UUID businessId, String status);

    Optional<Domain> findByIdAndBusinessId(UUID id, UUID businessId);

    Optional<Domain> findByDomainAndStatusNot(String domain, String status);

    Optional<Domain> findByDomainAndStatus(String domain, String status);
}
