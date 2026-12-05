package za.co.brightway.platform.shop.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.shared.account.AccountDirectory;
import za.co.brightway.platform.shared.crypto.FieldCipher;
import za.co.brightway.platform.shared.entitlement.EntitlementChecker;
import za.co.brightway.platform.shared.entitlement.Features;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.shop.domain.OrderItem;
import za.co.brightway.platform.shop.domain.Product;
import za.co.brightway.platform.shop.domain.ShopOrder;
import za.co.brightway.platform.shop.domain.ShopSettings;
import za.co.brightway.platform.shop.repo.OrderItemRepository;
import za.co.brightway.platform.shop.repo.ProductRepository;
import za.co.brightway.platform.shop.repo.ShopOrderRepository;
import za.co.brightway.platform.shop.repo.ShopSettingsRepository;
import za.co.brightway.platform.site.service.BusinessImages;
import za.co.brightway.platform.site.service.ImageFile;
import za.co.brightway.platform.site.service.SiteLookup;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.repo.BusinessRepository;

/**
 * The shopper's side, reached anonymously through the business's website address. A shop is open only
 * when the website is published and not paused, the owner switched the shop on, and the plan includes it.
 * Prices always come from the database, never from the shopper's browser.
 */
@Service
public class CheckoutService {

    static final int MAX_LINES = 50;
    static final int MAX_QUANTITY = 99;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final SiteLookup sites;
    private final BusinessRepository businesses;
    private final EntitlementChecker entitlements;
    private final AccountDirectory accounts;
    private final FieldCipher cipher;
    private final BusinessImages images;
    private final ShopSettingsRepository settingsRepo;
    private final ProductRepository products;
    private final ShopOrderRepository orders;
    private final OrderItemRepository orderItems;
    private final ShopNotifications notifications;
    private final ObjectMapper json;

    public CheckoutService(SiteLookup sites, BusinessRepository businesses, EntitlementChecker entitlements,
                           AccountDirectory accounts, FieldCipher cipher, BusinessImages images,
                           ShopSettingsRepository settingsRepo, ProductRepository products,
                           ShopOrderRepository orders, OrderItemRepository orderItems,
                           ShopNotifications notifications, ObjectMapper json) {
        this.sites = sites;
        this.businesses = businesses;
        this.entitlements = entitlements;
        this.accounts = accounts;
        this.cipher = cipher;
        this.images = images;
        this.settingsRepo = settingsRepo;
        this.products = products;
        this.orders = orders;
        this.orderItems = orderItems;
        this.notifications = notifications;
        this.json = json;
    }

    private record OpenShop(Business business, ShopSettings settings) {
    }

    // ---- catalogue ----

    @Transactional(readOnly = true)
    public Map<String, Object> catalogue(String subdomain) {
        OpenShop shop = openShop(subdomain);
        List<Map<String, Object>> list = products
                .findByBusinessIdAndRemovedFalseOrderBySortOrderAscCreatedAtAsc(shop.business().getId()).stream()
                .map(ShopViews::product).toList();
        ShopSettings s = shop.settings();
        return ShopViews.map("businessName", shop.business().getName(), "currency", "ZAR",
                "products", list, "fulfilment", ShopViews.fulfilment(s),
                "payment", ShopViews.map("eft", s.isEftEnabled() && s.hasBank(), "cash", s.isCashEnabled()));
    }

    /** Only pictures used by a product in this shop are served. */
    @Transactional(readOnly = true)
    public ImageFile image(String subdomain, UUID assetId) {
        OpenShop shop = openShop(subdomain);
        boolean used = products.findByBusinessIdAndRemovedFalseOrderBySortOrderAscCreatedAtAsc(shop.business().getId())
                .stream().anyMatch(p -> p.getImageAssetIds().contains(assetId.toString()));
        if (!used) {
            throw ApiException.notFound("We couldn't find that picture.");
        }
        return images.read(shop.business().getId(), assetId);
    }

    // ---- checkout ----

    public record Line(String productId, Integer quantity) {
    }

    public record OrderRequest(List<Line> items, String customerName, String customerPhone, String customerEmail,
                               String fulfilment, String deliveryAddress, String note, String paymentMethod,
                               String idempotencyKey, String website) {
    }

    @Transactional
    public Map<String, Object> placeOrder(String subdomain, OrderRequest r) {
        Business business = openBusiness(subdomain);
        UUID businessId = business.getId();
        if (r.website() != null && !r.website().isBlank()) {
            // Honeypot field that people never see or fill in.
            throw ShopInput.bad("INVALID_ORDER", "We couldn't place your order. Please try again.");
        }
        String key = r.idempotencyKey() == null ? null : r.idempotencyKey().trim();
        if (key != null && !key.matches("[A-Za-z0-9-]{8,80}")) {
            key = null;
        }
        if (key != null) {
            var existing = orders.findByBusinessIdAndIdempotencyKey(businessId, key);
            if (existing.isPresent()) {
                return confirmationView(business, existing.get());
            }
        }

        // First read of the shop row in this transaction, under a write lock, so the order number is current.
        ShopSettings s = settingsRepo.lockForOrder(businessId).filter(ShopSettings::isEnabled).orElseThrow(this::closed);

        String name = ShopInput.text(r.customerName(), "your name", 120, true);
        String phone = ShopInput.phone(r.customerPhone());
        String email = ShopInput.email(r.customerEmail(), false);
        String note = ShopInput.text(r.note(), "note", 500, false);

        String fulfilment = ShopInput.upper(r.fulfilment());
        String address = null;
        if (ShopOrder.DELIVERY.equals(fulfilment) && s.isDeliveryEnabled()) {
            address = ShopInput.text(r.deliveryAddress(), "delivery address", 500, true);
        } else if (!(ShopOrder.COLLECTION.equals(fulfilment) && s.isCollectionEnabled())) {
            throw ShopInput.bad("INVALID_FULFILMENT", "Please choose collection or delivery.");
        }

        String payment = ShopInput.upper(r.paymentMethod());
        boolean eftAllowed = s.isEftEnabled() && s.hasBank();
        if (!(ShopOrder.EFT.equals(payment) && eftAllowed) && !(ShopOrder.CASH.equals(payment) && s.isCashEnabled())) {
            throw ShopInput.bad("INVALID_PAYMENT", "Please choose how you want to pay.");
        }

        List<Line> lines = r.items() == null ? List.of() : r.items();
        if (lines.isEmpty()) {
            throw ShopInput.bad("EMPTY_CART", "Your cart is empty.");
        }
        if (lines.size() > MAX_LINES) {
            throw ShopInput.bad("TOO_MANY_ITEMS", "Please order up to " + MAX_LINES + " different products at a time.");
        }
        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        for (Line line : lines) {
            UUID id;
            try {
                id = UUID.fromString(line.productId());
            } catch (IllegalArgumentException | NullPointerException e) {
                throw ShopInput.bad("UNKNOWN_PRODUCT", "One of the products in your cart is no longer available.");
            }
            int q = line.quantity() == null ? 0 : line.quantity();
            int total = quantities.getOrDefault(id, 0) + q;
            if (q < 1 || total > MAX_QUANTITY) {
                throw ShopInput.bad("INVALID_QUANTITY", "Please choose between 1 and " + MAX_QUANTITY + " of each product.");
            }
            quantities.put(id, total);
        }

        List<Product> chosen = new ArrayList<>();
        long subtotal = 0;
        for (Map.Entry<UUID, Integer> e : quantities.entrySet()) {
            Product p = products.findByIdAndBusinessIdAndRemovedFalse(e.getKey(), businessId)
                    .orElseThrow(() -> ShopInput.bad("UNKNOWN_PRODUCT",
                            "One of the products in your cart is no longer available. Please check your cart."));
            if (!p.isInStock()) {
                throw ApiException.conflict("OUT_OF_STOCK", p.getName() + " is sold out. Please remove it from your cart.");
            }
            chosen.add(p);
            subtotal += p.getPriceCents() * e.getValue();
        }
        if (subtotal < s.getMinOrderCents()) {
            throw ShopInput.bad("BELOW_MINIMUM", "The minimum order is " + ShopInput.rands(s.getMinOrderCents()) + ".");
        }
        long delivery = ShopOrder.DELIVERY.equals(fulfilment) ? s.getDeliveryFeeCents() : 0;

        int number = s.nextOrderNumber();
        settingsRepo.save(s);
        String instructions = ShopOrder.EFT.equals(payment) ? cipher.encrypt(bankSnapshot(s)) : null;
        ShopOrder order = orders.save(new ShopOrder(businessId, number, newToken(), name, phone, email, fulfilment,
                address, note, payment, subtotal, delivery, instructions, key));
        List<OrderItem> items = new ArrayList<>();
        int sort = 0;
        for (Product p : chosen) {
            items.add(new OrderItem(order.getId(), p.getId(), p.getName(), p.getPriceCents(), quantities.get(p.getId()), sort++));
        }
        orderItems.saveAll(items);

        Map<String, Object> view = confirmationView(business, order, items);
        notifyOwner(business, order, items);
        notifications.orderToCustomer(business.getName(), order, items, paymentEmailHtml(view));
        return view;
    }

    /** The shopper's confirmation page. The token in the link is the only way in. */
    @Transactional(readOnly = true)
    public Map<String, Object> confirmation(String subdomain, String token) {
        var site = sites.bySubdomain(subdomain).filter(SiteLookup.SiteRef::published)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that order."));
        Business business = businesses.findById(site.businessId())
                .orElseThrow(() -> ApiException.notFound("We couldn't find that order."));
        if (token == null || !token.matches("[A-Za-z0-9_-]{20,64}")) {
            throw ApiException.notFound("We couldn't find that order.");
        }
        ShopOrder order = orders.findByBusinessIdAndPublicToken(business.getId(), token)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that order."));
        return confirmationView(business, order);
    }

    // ---- internals ----

    private OpenShop openShop(String subdomain) {
        Business business = openBusiness(subdomain);
        ShopSettings settings = settingsRepo.findById(business.getId())
                .filter(ShopSettings::isEnabled)
                .orElseThrow(this::closed);
        return new OpenShop(business, settings);
    }

    /** Published, not paused, and on a plan with the shop. Does not read the shop settings row. */
    private Business openBusiness(String subdomain) {
        var site = sites.bySubdomain(subdomain == null ? "" : subdomain)
                .filter(r -> r.published() && !r.suspended())
                .orElseThrow(this::closed);
        if (!entitlements.has(site.businessId(), Features.ECOMMERCE)) {
            throw closed();
        }
        return businesses.findById(site.businessId()).orElseThrow(this::closed);
    }

    private ApiException closed() {
        return ApiException.notFound("This shop isn't open right now.");
    }

    private String bankSnapshot(ShopSettings s) {
        Map<String, Object> m = ShopViews.map("bankName", s.getBankName(),
                "accountHolder", cipher.decrypt(s.getBankAccountHolder()),
                "accountNumber", cipher.decrypt(s.getBankAccountNumber()),
                "branchCode", s.getBankBranchCode(), "accountType", s.getBankAccountType());
        try {
            return json.writeValueAsString(m);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, Object> confirmationView(Business business, ShopOrder order) {
        return confirmationView(business, order, orderItems.findByOrderIdOrderBySortOrderAsc(order.getId()));
    }

    private Map<String, Object> confirmationView(Business business, ShopOrder order, List<OrderItem> items) {
        Map<String, Object> m = ShopViews.order(order, items);
        m.put("token", order.getPublicToken());
        m.put("businessName", business.getName());
        m.put("businessWhatsapp", business.getWhatsAppNumber());
        m.put("businessPhone", business.getPhoneNumber());
        if (order.getPaymentInstructions() != null) {
            try {
                Map<String, Object> bank = json.readValue(cipher.decrypt(order.getPaymentInstructions()), MAP);
                bank.put("reference", order.paymentReference());
                bank.put("amountCents", order.getTotalCents());
                m.put("bank", bank);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException(e);
            }
        }
        return m;
    }

    @SuppressWarnings("unchecked")
    private static String paymentEmailHtml(Map<String, Object> view) {
        Object raw = view.get("bank");
        if (!(raw instanceof Map<?, ?>)) {
            return "<p>Please pay in cash when you " + (ShopOrder.DELIVERY.equals(view.get("fulfilment"))
                    ? "receive your order." : "collect your order.") + "</p>";
        }
        Map<String, Object> bank = (Map<String, Object>) raw;
        return "<p><strong>Please pay by EFT</strong></p><table cellpadding=\"4\">"
                + row("Bank", bank.get("bankName")) + row("Account holder", bank.get("accountHolder"))
                + row("Account number", bank.get("accountNumber")) + row("Branch code", bank.get("branchCode"))
                + row("Reference", bank.get("reference"))
                + row("Amount", ShopInput.rands(((Number) bank.get("amountCents")).longValue())) + "</table>"
                + "<p>Use the reference exactly as shown so the business can match your payment.</p>";
    }

    private static String row(String label, Object value) {
        return "<tr><td>" + label + "</td><td>" + ShopNotifications.esc(String.valueOf(value)) + "</td></tr>";
    }

    private void notifyOwner(Business business, ShopOrder order, List<OrderItem> items) {
        Set<String> to = new LinkedHashSet<>();
        accounts.emailOf(business.getOwnerUserId()).ifPresent(to::add);
        if (business.getEmail() != null) {
            to.add(business.getEmail());
        }
        to.forEach(address -> notifications.newOrderToOwner(address, business.getName(), order, items));
    }

    private static String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
