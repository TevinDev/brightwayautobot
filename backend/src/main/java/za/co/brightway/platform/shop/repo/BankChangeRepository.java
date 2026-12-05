package za.co.brightway.platform.shop.repo;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.shop.domain.BankChange;

public interface BankChangeRepository extends JpaRepository<BankChange, UUID> {

    List<BankChange> findTop10ByBusinessIdAndKindOrderByCreatedAtDesc(UUID businessId, String kind);
}
