package za.co.brightway.platform.billing.repo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import za.co.brightway.platform.billing.domain.Subscription;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    @Query("select s from Subscription s where s.businessId = :businessId and s.status in ('TRIAL', 'ACTIVE', 'PAST_DUE')")
    Optional<Subscription> findLive(@Param("businessId") UUID businessId);

    Optional<Subscription> findFirstByBusinessIdOrderByCreatedAtDesc(UUID businessId);

    List<Subscription> findByStatusAndCurrentPeriodEndLessThanEqual(String status, Instant at);

    List<Subscription> findByStatusAndPastDueSinceLessThanEqual(String status, Instant at);

    boolean existsByBusinessIdAndTrialEndsAtIsNotNull(UUID businessId);

    /** True when any website owned by this account has ever had a free trial. One trial per account. */
    @Query("select count(s) > 0 from Subscription s where s.trialEndsAt is not null "
            + "and s.businessId in (select b.id from Business b where b.ownerUserId = :userId)")
    boolean trialUsedByAccount(@Param("userId") UUID userId);

    /** True when any website owned by this account has a paid (not trial) plan in date. */
    @Query("select count(s) > 0 from Subscription s where s.status = 'ACTIVE' and s.currentPeriodEnd > :now "
            + "and s.businessId in (select b.id from Business b where b.ownerUserId = :userId)")
    boolean hasPaidPlan(@Param("userId") UUID userId, @Param("now") Instant now);

    /** Paid (not trial) plans in date on any website of this account. */
    @Query("select s from Subscription s where s.status = 'ACTIVE' and s.currentPeriodEnd > :now "
            + "and s.businessId in (select b.id from Business b where b.ownerUserId = :userId)")
    List<Subscription> findPaidForAccount(@Param("userId") UUID userId, @Param("now") Instant now);

    long countByStatus(String status);

    List<Subscription> findByStatus(String status);
}
