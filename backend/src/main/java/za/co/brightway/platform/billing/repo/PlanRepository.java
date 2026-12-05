package za.co.brightway.platform.billing.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.billing.domain.Plan;

public interface PlanRepository extends JpaRepository<Plan, UUID> {

    List<Plan> findByActiveTrueOrderBySortOrderAsc();

    List<Plan> findAllByOrderBySortOrderAsc();

    Optional<Plan> findByCode(String code);

    Optional<Plan> findByCodeAndActiveTrue(String code);
}
