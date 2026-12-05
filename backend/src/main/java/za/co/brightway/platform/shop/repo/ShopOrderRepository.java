package za.co.brightway.platform.shop.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import za.co.brightway.platform.shop.domain.ShopOrder;

public interface ShopOrderRepository extends JpaRepository<ShopOrder, UUID> {

    List<ShopOrder> findTop100ByBusinessIdOrderByCreatedAtDesc(UUID businessId);

    List<ShopOrder> findTop100ByBusinessIdAndStatusOrderByCreatedAtDesc(UUID businessId, String status);

    Optional<ShopOrder> findByIdAndBusinessId(UUID id, UUID businessId);

    Optional<ShopOrder> findByBusinessIdAndPublicToken(UUID businessId, String publicToken);

    Optional<ShopOrder> findByBusinessIdAndIdempotencyKey(UUID businessId, String idempotencyKey);

    /** Row lock so two notifications for the same order can't both act on it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ShopOrder o where o.id = :id")
    Optional<ShopOrder> lockById(@Param("id") UUID id);

    long countByBusinessIdAndStatus(UUID businessId, String status);
}
