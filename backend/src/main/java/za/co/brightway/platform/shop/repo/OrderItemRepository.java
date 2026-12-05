package za.co.brightway.platform.shop.repo;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.shop.domain.OrderItem;

public interface OrderItemRepository extends JpaRepository<OrderItem, UUID> {

    List<OrderItem> findByOrderIdOrderBySortOrderAsc(UUID orderId);

    List<OrderItem> findByOrderIdInOrderBySortOrderAsc(Collection<UUID> orderIds);
}
