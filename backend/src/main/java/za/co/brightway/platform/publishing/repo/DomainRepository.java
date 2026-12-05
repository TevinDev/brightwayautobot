package za.co.brightway.platform.publishing.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import za.co.brightway.platform.publishing.domain.Domain;

public interface DomainRepository extends JpaRepository<Domain, UUID> {

    List<Domain> findByBusinessIdAndStatusNotOrderByCreatedAtDesc(UUID businessId, String status);

    Optional<Domain> findByIdAndBusinessId(UUID id, UUID businessId);

    Optional<Domain> findByDomainAndStatusNot(String domain, String status);

    Optional<Domain> findByDomainAndStatus(String domain, String status);

    /**
     * Takes the right to call the registrar for one paid domain. Returns 1 for exactly one caller, so the
     * payment callback and the retry job never register the same domain at the same time.
     */
    @Modifying
    @Query("update Domain d set d.lastCheckedAt = :now, d.registerAttempts = d.registerAttempts + 1 "
            + "where d.id = :id and d.status = 'REGISTERING' "
            + "and (d.lastCheckedAt is null or d.lastCheckedAt < :retryBefore)")
    int claimForRegistration(@Param("id") UUID id, @Param("now") Instant now, @Param("retryBefore") Instant retryBefore);

    @Query("select d.id from Domain d where d.status = 'REGISTERING' and d.registerAttempts < :maxAttempts "
            + "and (d.lastCheckedAt is null or d.lastCheckedAt < :retryBefore)")
    List<UUID> findRegistrationsToRetry(@Param("retryBefore") Instant retryBefore,
                                        @Param("maxAttempts") int maxAttempts);

    @Query("select d from Domain d where d.status = 'AWAITING_PAYMENT' and d.createdAt < :before")
    List<Domain> findStaleAwaitingPayment(@Param("before") Instant before);
}
