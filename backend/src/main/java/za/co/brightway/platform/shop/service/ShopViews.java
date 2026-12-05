package za.co.brightway.platform.shop.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import za.co.brightway.platform.shop.domain.OrderItem;
import za.co.brightway.platform.shop.domain.Product;
import za.co.brightway.platform.shop.domain.ShopOrder;
import za.co.brightway.platform.shop.domain.ShopSettings;

/** Response shapes shared by the owner and shopper APIs. */
final class ShopViews {

    private ShopViews() {
    }

    static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    static Map<String, Object> product(Product p) {
        return map("id", p.getId().toString(), "name", p.getName(), "description", p.getDescription(),
                "category", p.getCategory(), "priceCents", p.getPriceCents(),
                "imageAssetIds", p.getImageAssetIds(), "inStock", p.isInStock());
    }

    static Map<String, Object> fulfilment(ShopSettings s) {
        return map("collection", s.isCollectionEnabled(), "collectionNote", s.getCollectionNote(),
                "delivery", s.isDeliveryEnabled(), "deliveryFeeCents", s.getDeliveryFeeCents(),
                "deliveryNote", s.getDeliveryNote(), "minOrderCents", s.getMinOrderCents());
    }

    static String statusLabel(String status) {
        return switch (status) {
            case ShopOrder.NEW -> "New";
            case ShopOrder.PAID -> "Paid";
            case ShopOrder.READY -> "Ready";
            case ShopOrder.COMPLETED -> "Completed";
            case ShopOrder.CANCELLED -> "Cancelled";
            default -> status;
        };
    }

    static List<Map<String, Object>> items(List<OrderItem> items) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (OrderItem i : items) {
            out.add(map("productId", i.getProductId() == null ? null : i.getProductId().toString(),
                    "name", i.getName(), "unitPriceCents", i.getUnitPriceCents(),
                    "quantity", i.getQuantity(), "lineTotalCents", i.getLineTotalCents()));
        }
        return out;
    }

    /** Fields both the owner and the shopper may see. */
    static Map<String, Object> order(ShopOrder o, List<OrderItem> items) {
        return map("orderNumber", o.getOrderNumber(), "status", o.getStatus(), "statusLabel", statusLabel(o.getStatus()),
                "createdAt", o.getCreatedAt().toString(), "customerName", o.getCustomerName(),
                "fulfilment", o.getFulfilment(), "deliveryAddress", o.getDeliveryAddress(),
                "paymentMethod", o.getPaymentMethod(), "paymentReference", o.paymentReference(),
                "subtotalCents", o.getSubtotalCents(), "deliveryCents", o.getDeliveryCents(),
                "totalCents", o.getTotalCents(), "items", items(items));
    }
}
