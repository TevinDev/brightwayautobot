package za.co.brightway.platform.shop.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** A line on an order. Name and price are copied from the product when the order is placed. */
@Entity
@Table(name = "shop_order_items")
public class OrderItem {

    @Id
    private UUID id;

    private UUID orderId;
    private UUID productId;
    private String name;
    private long unitPriceCents;
    private int quantity;
    private long lineTotalCents;
    private int sortOrder;

    protected OrderItem() {
    }

    public OrderItem(UUID orderId, UUID productId, String name, long unitPriceCents, int quantity, int sortOrder) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.productId = productId;
        this.name = name;
        this.unitPriceCents = unitPriceCents;
        this.quantity = quantity;
        this.lineTotalCents = unitPriceCents * quantity;
        this.sortOrder = sortOrder;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getProductId() {
        return productId;
    }

    public String getName() {
        return name;
    }

    public long getUnitPriceCents() {
        return unitPriceCents;
    }

    public int getQuantity() {
        return quantity;
    }

    public long getLineTotalCents() {
        return lineTotalCents;
    }
}
