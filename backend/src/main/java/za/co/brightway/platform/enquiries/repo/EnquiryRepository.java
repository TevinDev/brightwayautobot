package za.co.brightway.platform.enquiries.repo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.enquiries.domain.Enquiry;

public interface EnquiryRepository extends JpaRepository<Enquiry, UUID> {

    List<Enquiry> findTop200ByBusinessIdOrderByCreatedAtDesc(UUID businessId);

    List<Enquiry> findTop200ByBusinessIdAndStatusOrderByCreatedAtDesc(UUID businessId, String status);

    Optional<Enquiry> findByIdAndBusinessId(UUID id, UUID businessId);

    long countByBusinessIdAndStatus(UUID businessId, String status);

    long countByBusinessIdAndCreatedAtAfter(UUID businessId, Instant since);
}
