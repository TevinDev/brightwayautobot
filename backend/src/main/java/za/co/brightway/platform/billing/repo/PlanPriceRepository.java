package za.co.brightway.platform.billing.repo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.billing.domain.PlanPrice;

public interface PlanPriceRepository extends JpaRepository<PlanPrice, UUID> {

    /** The price in effect at the given moment. */
    Optional<PlanPrice> findFirstByPlanIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(UUID planId, Instant at);

    List<PlanPrice> findByPlanIdOrderByEffectiveFromDesc(UUID planId);
}
