package za.co.brightway.platform.support.repo;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.support.domain.SupportMessage;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, UUID> {

    List<SupportMessage> findByRequestIdOrderByCreatedAtAsc(UUID requestId);

    SupportMessage findFirstByRequestIdOrderByCreatedAtDesc(UUID requestId);
}
