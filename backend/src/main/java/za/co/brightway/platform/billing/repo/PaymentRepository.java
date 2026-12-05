package za.co.brightway.platform.billing.repo;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import za.co.brightway.platform.billing.domain.Payment;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    /** Row lock so a payment is settled exactly once even when a webhook is retried concurrently. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findForUpdate(@Param("id") UUID id);

    Optional<Payment> findByProviderAndProviderRef(String provider, String providerRef);

    Optional<Payment> findFirstByBusinessIdAndIdempotencyKey(UUID businessId, String key);

    Optional<Payment> findFirstByBusinessIdAndPurposeAndPlanIdAndStatusAndMethodOrderByCreatedAtDesc(
            UUID businessId, String purpose, UUID planId, String status, String method);

    Optional<Payment> findFirstByDomainIdAndStatusOrderByCreatedAtDesc(UUID domainId, String status);

    List<Payment> findByBusinessIdOrderByCreatedAtDesc(UUID businessId);

    Page<Payment> findByStatus(String status, Pageable pageable);
}
