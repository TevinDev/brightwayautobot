package za.co.brightway.platform.shop.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "shop_orders")
public class ShopOrder {

    public static final String NEW = "NEW";
    public static final String PAID = "PAID";
    public static final String READY = "READY";
    public static final String COMPLETED = "COMPLETED";
    public static final String CANCELLED = "CANCELLED";

    public static final String COLLECTION = "COLLECTION";
    public static final String DELIVERY = "DELIVERY";
    public static final String EFT = "EFT";
    public static final String CASH = "CASH";
    public static final String CARD = "CARD";

    /** Where an order may go next. COMPLETED and CANCELLED are final. */
    private static final Map<String, Set<String>> NEXT = Map.of(
            NEW, Set.of(PAID, READY, COMPLETED, CANCELLED),
            PAID, Set.of(READY, COMPLETED, CANCELLED),
            READY, Set.of(PAID, COMPLETED, CANCELLED),
            COMPLETED, Set.of(),
            CANCELLED, Set.of());

    @Id
    private UUID id;

    private UUID businessId;
    private int orderNumber;
    private String publicToken;
    private String status;
    private String customerName;
    private String customerPhone;
    private String customerEmail;
    private String fulfilment;
    private String deliveryAddress;
    private String note;
    private String paymentMethod;
    private long subtotalCents;
    private long deliveryCents;
    private long totalCents;
    private String paymentInstructions;
    private String idempotencyKey;
    private String payfastPaymentId;
    private Instant paidAt;
    private Instant cancelledAt;
    private Instant createdAt;
    private Instant updatedAt;

    protected ShopOrder() {
    }

    public ShopOrder(UUID businessId, int orderNumber, String publicToken, String customerName, String customerPhone,
                     String customerEmail, String fulfilment, String deliveryAddress, String note, String paymentMethod,
                     long subtotalCents, long deliveryCents, String paymentInstructions, String idempotencyKey) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.orderNumber = orderNumber;
        this.publicToken = publicToken;
        this.status = NEW;
        this.customerName = customerName;
        this.customerPhone = customerPhone;
        this.customerEmail = customerEmail;
        this.fulfilment = fulfilment;
        this.deliveryAddress = deliveryAddress;
        this.note = note;
        this.paymentMethod = paymentMethod;
        this.subtotalCents = subtotalCents;
        this.deliveryCents = deliveryCents;
        this.totalCents = subtotalCents + deliveryCents;
        this.paymentInstructions = paymentInstructions;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public static boolean isStatus(String value) {
        return NEXT.containsKey(value);
    }

    public boolean canMoveTo(String next) {
        return NEXT.getOrDefault(status, Set.of()).contains(next);
    }

    public void moveTo(String next) {
        Instant now = Instant.now();
        if (PAID.equals(next) && paidAt == null) {
            paidAt = now;
        }
        if (CANCELLED.equals(next)) {
            cancelledAt = now;
        }
        this.status = next;
        this.updatedAt = now;
    }

    /** True for a card order the shopper has not paid yet. The business should not start on it. */
    public boolean awaitingCard() {
        return CARD.equals(paymentMethod) && paidAt == null;
    }

    /** Records PayFast's payment number and marks the order paid. */
    public void paidByCard(String payfastPaymentId) {
        this.payfastPaymentId = payfastPaymentId;
        moveTo(PAID);
    }

    public String getPayfastPaymentId() {
        return payfastPaymentId;
    }

    /** Payment reference the shopper uses for EFT. Short enough for every SA banking app. */
    public String paymentReference() {
        return "ORDER" + orderNumber;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public int getOrderNumber() {
        return orderNumber;
    }

    public String getPublicToken() {
        return publicToken;
    }

    public String getStatus() {
        return status;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public String getFulfilment() {
        return fulfilment;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public String getNote() {
        return note;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public long getSubtotalCents() {
        return subtotalCents;
    }

    public long getDeliveryCents() {
        return deliveryCents;
    }

    public long getTotalCents() {
        return totalCents;
    }

    public String getPaymentInstructions() {
        return paymentInstructions;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
