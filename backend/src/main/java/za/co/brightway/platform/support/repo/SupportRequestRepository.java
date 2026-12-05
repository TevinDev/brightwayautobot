package za.co.brightway.platform.support.repo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.support.domain.SupportRequest;

public interface SupportRequestRepository extends JpaRepository<SupportRequest, UUID> {

    List<SupportRequest> findTop100ByUserIdOrderByUpdatedAtDesc(UUID userId);

    Optional<SupportRequest> findByIdAndUserId(UUID id, UUID userId);

    List<SupportRequest> findTop200ByOrderByUpdatedAtDesc();

    List<SupportRequest> findTop200ByStatusOrderByUpdatedAtDesc(String status);

    long countByUserIdAndStatusNot(UUID userId, String status);

    long countByUserIdAndCreatedAtAfter(UUID userId, Instant since);

    long countByStatus(String status);
}
