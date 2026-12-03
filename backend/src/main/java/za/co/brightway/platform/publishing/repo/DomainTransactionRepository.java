package za.co.brightway.platform.publishing.repo;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.publishing.domain.DomainTransaction;

public interface DomainTransactionRepository extends JpaRepository<DomainTransaction, UUID> {
}
