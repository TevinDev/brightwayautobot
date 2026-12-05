package za.co.brightway.platform.shop.repo;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import za.co.brightway.platform.shop.domain.ShopSettings;

public interface ShopSettingsRepository extends JpaRepository<ShopSettings, UUID> {

    /** Row lock used while allocating an order number, so two shoppers never get the same one. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ShopSettings s where s.businessId = :businessId")
    Optional<ShopSettings> lockForOrder(@Param("businessId") UUID businessId);
}
