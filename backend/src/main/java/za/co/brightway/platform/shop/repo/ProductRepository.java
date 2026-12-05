package za.co.brightway.platform.shop.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import za.co.brightway.platform.shop.domain.Product;

public interface ProductRepository extends JpaRepository<Product, UUID> {

    List<Product> findByBusinessIdAndRemovedFalseOrderBySortOrderAscCreatedAtAsc(UUID businessId);

    Optional<Product> findByIdAndBusinessIdAndRemovedFalse(UUID id, UUID businessId);

    long countByBusinessIdAndRemovedFalse(UUID businessId);

    @Query("select coalesce(max(p.sortOrder), 0) from Product p where p.businessId = :businessId")
    int maxSortOrder(@Param("businessId") UUID businessId);
}
