package za.co.brightway.platform.shop.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "products")
public class Product {

    @Id
    private UUID id;

    private UUID businessId;
    private String name;
    private String description;
    private String category;
    private long priceCents;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> imageAssetIds;

    private boolean inStock;
    private boolean removed;
    private int sortOrder;
    private Instant createdAt;
    private Instant updatedAt;

    protected Product() {
    }

    public Product(UUID businessId, int sortOrder) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.sortOrder = sortOrder;
        this.imageAssetIds = new ArrayList<>();
        this.inStock = true;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void update(String name, String description, String category, long priceCents,
                       List<String> imageAssetIds, boolean inStock) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.priceCents = priceCents;
        this.imageAssetIds = new ArrayList<>(imageAssetIds);
        this.inStock = inStock;
        this.updatedAt = Instant.now();
    }

    public void remove() {
        this.removed = true;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getCategory() {
        return category;
    }

    public long getPriceCents() {
        return priceCents;
    }

    public List<String> getImageAssetIds() {
        return imageAssetIds == null ? List.of() : imageAssetIds;
    }

    public boolean isInStock() {
        return inStock;
    }

    public boolean isRemoved() {
        return removed;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
