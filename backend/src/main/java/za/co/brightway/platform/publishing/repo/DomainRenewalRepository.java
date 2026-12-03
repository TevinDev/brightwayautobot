package za.co.brightway.platform.publishing.repo;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.publishing.domain.DomainRenewal;

public interface DomainRenewalRepository extends JpaRepository<DomainRenewal, UUID> {

    List<DomainRenewal> findByDomainId(UUID domainId);
}
