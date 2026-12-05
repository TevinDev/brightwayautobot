package za.co.brightway.platform.shop.service;

import java.util.ArrayList;
import java.util.HashMap;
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
import za.co.brightway.platform.shared.web.CurrentUser;
import za.co.brightway.platform.shop.domain.BankChange;
import za.co.brightway.platform.shop.domain.OrderItem;
import za.co.brightway.platform.shop.domain.Product;
import za.co.brightway.platform.shop.domain.ShopOrder;
import za.co.brightway.platform.shop.domain.ShopSettings;
import za.co.brightway.platform.shop.repo.BankChangeRepository;
import za.co.brightway.platform.shop.repo.OrderItemRepository;
import za.co.brightway.platform.shop.repo.ProductRepository;
import za.co.brightway.platform.shop.repo.ShopOrderRepository;
import za.co.brightway.platform.shop.repo.ShopSettingsRepository;
import za.co.brightway.platform.site.service.BusinessImages;
import za.co.brightway.platform.site.service.SiteLookup;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.service.TenantAccess;

/** The business owner's side of the online shop. Every method resolves the business through TenantAccess. */
@Service
public class ShopService {

    static final int MAX_PRODUCTS = 200;
    static final int MAX_IMAGES = 6;
    static final Set<String> ACCOUNT_TYPES = Set.of("CHEQUE", "SAVINGS", "TRANSMISSION", "BUSINESS");

    private final TenantAccess tenantAccess;
    private final EntitlementChecker entitlements;
    private final AccountDirectory accounts;
    private final FieldCipher cipher;
    private final SiteLookup sites;
    private final BusinessImages images;
    private final ShopSettingsRepository settingsRepo;
    private final BankChangeRepository bankChanges;
    private final ProductRepository products;
    private final ShopOrderRepository orders;
    private final OrderItemRepository orderItems;
    private final ShopNotifications notifications;

    public ShopService(TenantAccess tenantAccess, EntitlementChecker entitlements, AccountDirectory accounts,
                       FieldCipher cipher, SiteLookup sites, BusinessImages images,
                       ShopSettingsRepository settingsRepo, BankChangeRepository bankChanges,
                       ProductRepository products, ShopOrderRepository orders, OrderItemRepository orderItems,
                       ShopNotifications notifications) {
        this.tenantAccess = tenantAccess;
        this.entitlements = entitlements;
        this.accounts = accounts;
        this.cipher = cipher;
        this.sites = sites;
        this.images = images;
        this.settingsRepo = settingsRepo;
        this.bankChanges = bankChanges;
        this.products = products;
        this.orders = orders;
        this.orderItems = orderItems;
        this.notifications = notifications;
    }

    // ---- overview and settings ----

    @Transactional(readOnly = true)
    public Map<String, Object> overview(UUID businessId) {
        tenantAccess.requireBusiness(businessId, false);
        ShopSettings s = settingsRepo.findById(businessId).orElse(ShopSettings.defaults(businessId));
        var site = sites.byBusinessId(businessId);
        List<Map<String, Object>> history = new ArrayList<>();
        for (BankChange c : bankChanges.findTop10ByBusinessIdAndKindOrderByCreatedAtDesc(businessId, BankChange.BANK)) {
            history.add(ShopViews.map("at", c.getCreatedAt().toString(), "bankName", c.getBankName(),
                    "accountLast4", c.getAccountLast4(), "removed", c.isRemoved()));
        }
        return ShopViews.map(
                "available", entitlements.has(businessId, Features.ECOMMERCE),
                "upgradeMessage", Features.upgradeMessage(Features.ECOMMERCE),
                "enabled", s.isEnabled(),
                "fulfilment", ShopViews.fulfilment(s),
                "payment", ShopViews.map("eft", s.isEftEnabled(), "cash", s.isCashEnabled()),
                "bank", bankView(s),
                "bankHistory", history,
                "site", site.map(r -> ShopViews.map("subdomain", r.subdomain(), "published", r.published())).orElse(null),
                "counts", ShopViews.map(
                        "products", products.countByBusinessIdAndRemovedFalse(businessId),
                        "newOrders", orders.countByBusinessIdAndStatus(businessId, ShopOrder.NEW)));
    }

    public record SettingsRequest(Boolean enabled, Boolean collectionEnabled, String collectionNote,
                                  Boolean deliveryEnabled, Long deliveryFeeCents, String deliveryNote,
                                  Long minOrderCents, Boolean eftEnabled, Boolean cashEnabled) {
    }

    @Transactional
    public Map<String, Object> updateSettings(UUID businessId, SettingsRequest r) {
        tenantAccess.requireBusiness(businessId, true);
        ShopSettings s = settingsRepo.findById(businessId).orElseGet(() -> ShopSettings.defaults(businessId));
        boolean collection = Boolean.TRUE.equals(r.collectionEnabled());
        boolean delivery = Boolean.TRUE.equals(r.deliveryEnabled());
        boolean eft = Boolean.TRUE.equals(r.eftEnabled());
        boolean cash = Boolean.TRUE.equals(r.cashEnabled());
        boolean enable = Boolean.TRUE.equals(r.enabled());
        if (eft && !s.hasBank()) {
            throw ShopInput.bad("BANK_REQUIRED", "Add your bank details first so customers know where to pay.");
        }
        if (enable) {
            entitlements.require(businessId, Features.ECOMMERCE);
            if (!collection && !delivery) {
                throw ShopInput.bad("FULFILMENT_REQUIRED", "Choose collection, delivery or both.");
            }
            if (!eft && !cash) {
                throw ShopInput.bad("PAYMENT_REQUIRED", "Choose how customers pay: EFT, cash or both.");
            }
        }
        s.update(collection, ShopInput.text(r.collectionNote(), "collection note", 240, false),
                delivery, ShopInput.cents(r.deliveryFeeCents(), "delivery fee", 1_000_000),
                ShopInput.text(r.deliveryNote(), "delivery note", 240, false),
                ShopInput.cents(r.minOrderCents(), "minimum order", 10_000_000), eft, cash);
        s.setEnabled(enable);
        settingsRepo.save(s);
        return overview(businessId);
    }

    // ---- bank details ----

    public record BankRequest(String bankName, String accountHolder, String accountNumber, String branchCode,
                              String accountType, String password) {
    }

    @Transactional
    public Map<String, Object> saveBank(UUID businessId, BankRequest r) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        confirmPassword(r.password());
        String bankName = ShopInput.text(r.bankName(), "bank name", 80, true);
        String holder = ShopInput.text(r.accountHolder(), "account holder name", 120, true);
        String number = r.accountNumber() == null ? "" : r.accountNumber().replaceAll("[\\s-]", "");
        if (!number.matches("\\d{6,16}")) {
            throw ShopInput.bad("INVALID_ACCOUNT_NUMBER", "Please check your account number. It should be 6 to 16 digits.");
        }
        String branch = r.branchCode() == null ? "" : r.branchCode().replaceAll("\\s", "");
        if (!branch.matches("\\d{6}")) {
            throw ShopInput.bad("INVALID_BRANCH_CODE", "Please check the branch code. It should be 6 digits.");
        }
        String type = ShopInput.upper(r.accountType());
        if (!ACCOUNT_TYPES.contains(type)) {
            throw ShopInput.bad("INVALID_ACCOUNT_TYPE", "Please choose the account type.");
        }
        ShopSettings s = settingsRepo.findById(businessId).orElseGet(() -> ShopSettings.defaults(businessId));
        String last4 = number.substring(number.length() - 4);
        s.changeBank(bankName, cipher.encrypt(holder), cipher.encrypt(number), last4, branch, type);
        settingsRepo.save(s);
        bankChanges.save(new BankChange(businessId, CurrentUser.get(), bankName, last4, false));
        notifyBankChange(business, last4, false);
        return overview(businessId);
    }

    @Transactional
    public Map<String, Object> removeBank(UUID businessId, String password) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        confirmPassword(password);
        ShopSettings s = settingsRepo.findById(businessId).orElseGet(() -> ShopSettings.defaults(businessId));
        if (s.hasBank()) {
            s.removeBank();
            if (s.isEnabled() && !s.isCashEnabled()) {
                s.setEnabled(false); // no way left for customers to pay
            }
            settingsRepo.save(s);
            bankChanges.save(new BankChange(businessId, CurrentUser.get(), null, null, true));
            notifyBankChange(business, null, true);
        }
        return overview(businessId);
    }

    // ---- products ----

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listProducts(UUID businessId) {
        tenantAccess.requireBusiness(businessId, false);
        return products.findByBusinessIdAndRemovedFalseOrderBySortOrderAscCreatedAtAsc(businessId).stream()
                .map(ShopViews::product).toList();
    }

    public record ProductRequest(String name, String description, String category, Long priceCents,
                                 List<String> imageAssetIds, Boolean inStock) {
    }

    @Transactional
    public Map<String, Object> createProduct(UUID businessId, ProductRequest r) {
        tenantAccess.requireBusiness(businessId, true);
        if (products.countByBusinessIdAndRemovedFalse(businessId) >= MAX_PRODUCTS) {
            throw ShopInput.bad("TOO_MANY_PRODUCTS", "You can have up to " + MAX_PRODUCTS + " products.");
        }
        Product p = new Product(businessId, products.maxSortOrder(businessId) + 1);
        apply(businessId, p, r);
        return ShopViews.product(products.save(p));
    }

    @Transactional
    public Map<String, Object> updateProduct(UUID businessId, UUID productId, ProductRequest r) {
        tenantAccess.requireBusiness(businessId, true);
        Product p = requireProduct(businessId, productId);
        apply(businessId, p, r);
        return ShopViews.product(products.save(p));
    }

    @Transactional
    public Map<String, Object> removeProduct(UUID businessId, UUID productId) {
        tenantAccess.requireBusiness(businessId, true);
        Product p = requireProduct(businessId, productId);
        p.remove();
        products.save(p);
        return ShopViews.map("removed", true);
    }

    // ---- orders ----

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listOrders(UUID businessId, String status) {
        tenantAccess.requireBusiness(businessId, false);
        String filter = ShopInput.upper(status);
        List<ShopOrder> found = filter.isEmpty()
                ? orders.findTop100ByBusinessIdOrderByCreatedAtDesc(businessId)
                : orders.findTop100ByBusinessIdAndStatusOrderByCreatedAtDesc(businessId, requireStatus(filter));
        Map<UUID, List<OrderItem>> byOrder = new HashMap<>();
        if (!found.isEmpty()) {
            for (OrderItem i : orderItems.findByOrderIdInOrderBySortOrderAsc(found.stream().map(ShopOrder::getId).toList())) {
                byOrder.computeIfAbsent(i.getOrderId(), k -> new ArrayList<>()).add(i);
            }
        }
        return found.stream().map(o -> ownerOrder(o, byOrder.getOrDefault(o.getId(), List.of()))).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOrder(UUID businessId, UUID orderId) {
        tenantAccess.requireBusiness(businessId, false);
        ShopOrder o = requireOrder(businessId, orderId);
        return ownerOrder(o, orderItems.findByOrderIdOrderBySortOrderAsc(o.getId()));
    }

    @Transactional
    public Map<String, Object> changeStatus(UUID businessId, UUID orderId, String status) {
        tenantAccess.requireBusiness(businessId, true);
        ShopOrder o = requireOrder(businessId, orderId);
        String next = requireStatus(ShopInput.upper(status));
        if (!next.equals(o.getStatus())) {
            if (!o.canMoveTo(next)) {
                throw ApiException.conflict("INVALID_STATUS_CHANGE", "This order is "
                        + ShopViews.statusLabel(o.getStatus()).toLowerCase() + " and can't be changed to "
                        + ShopViews.statusLabel(next).toLowerCase() + ".");
            }
            o.moveTo(next);
            orders.save(o);
        }
        return ownerOrder(o, orderItems.findByOrderIdOrderBySortOrderAsc(o.getId()));
    }

    // ---- internals ----

    private Map<String, Object> bankView(ShopSettings s) {
        if (!s.hasBank()) {
            return ShopViews.map("configured", false);
        }
        return ShopViews.map("configured", true, "bankName", s.getBankName(),
                "accountHolder", cipher.decrypt(s.getBankAccountHolder()),
                "accountNumberMasked", "•••• " + s.getBankAccountLast4(),
                "branchCode", s.getBankBranchCode(), "accountType", s.getBankAccountType(),
                "updatedAt", s.getBankUpdatedAt() == null ? null : s.getBankUpdatedAt().toString());
    }

    private void confirmPassword(String password) {
        if (password == null || password.isBlank() || !accounts.passwordMatches(CurrentUser.get(), password)) {
            // 400, not 401: a wrong confirmation password must not sign the owner out.
            throw ShopInput.bad("WRONG_PASSWORD", "That password is not correct. Please try again.");
        }
    }

    private void notifyBankChange(Business business, String last4, boolean removed) {
        Set<String> recipients = new LinkedHashSet<>();
        accounts.emailOf(CurrentUser.get()).ifPresent(recipients::add);
        accounts.emailOf(business.getOwnerUserId()).ifPresent(recipients::add);
        if (business.getEmail() != null) {
            recipients.add(business.getEmail());
        }
        recipients.forEach(to -> notifications.bankDetailsChanged(to, business.getName(), last4, removed));
    }

    private void apply(UUID businessId, Product p, ProductRequest r) {
        String name = ShopInput.text(r.name(), "product name", 120, true);
        long price = r.priceCents() == null ? -1 : r.priceCents();
        if (price < 0 || price > ShopInput.MAX_PRICE_CENTS) {
            throw ShopInput.bad("INVALID_PRICE", "Please enter a price, for example 49.99.");
        }
        List<String> pictures = new ArrayList<>();
        if (r.imageAssetIds() != null) {
            if (r.imageAssetIds().size() > MAX_IMAGES) {
                throw ShopInput.bad("TOO_MANY_IMAGES", "You can add up to " + MAX_IMAGES + " pictures to a product.");
            }
            for (String raw : r.imageAssetIds()) {
                UUID id;
                try {
                    id = UUID.fromString(raw);
                } catch (IllegalArgumentException | NullPointerException e) {
                    throw ShopInput.bad("INVALID_IMAGE", "That picture isn't available. Please upload it again.");
                }
                if (!images.belongsTo(businessId, id)) {
                    throw ShopInput.bad("INVALID_IMAGE", "That picture isn't available. Please upload it again.");
                }
                if (!pictures.contains(id.toString())) {
                    pictures.add(id.toString());
                }
            }
        }
        p.update(name, ShopInput.text(r.description(), "description", 1000, false),
                ShopInput.text(r.category(), "category", 60, false), price, pictures,
                r.inStock() == null || r.inStock());
    }

    private Product requireProduct(UUID businessId, UUID productId) {
        return products.findByIdAndBusinessIdAndRemovedFalse(productId, businessId)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that product."));
    }

    private ShopOrder requireOrder(UUID businessId, UUID orderId) {
        return orders.findByIdAndBusinessId(orderId, businessId)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that order."));
    }

    private static String requireStatus(String status) {
        if (!ShopOrder.isStatus(status)) {
            throw ShopInput.bad("INVALID_STATUS", "Please choose a valid order status.");
        }
        return status;
    }

    private Map<String, Object> ownerOrder(ShopOrder o, List<OrderItem> items) {
        Map<String, Object> m = ShopViews.order(o, items);
        m.put("id", o.getId().toString());
        m.put("customerPhone", o.getCustomerPhone());
        m.put("customerEmail", o.getCustomerEmail());
        m.put("note", o.getNote());
        m.put("paidAt", o.getPaidAt() == null ? null : o.getPaidAt().toString());
        m.put("updatedAt", o.getUpdatedAt().toString());
        List<String> next = new ArrayList<>();
        for (String s : List.of(ShopOrder.PAID, ShopOrder.READY, ShopOrder.COMPLETED, ShopOrder.CANCELLED)) {
            if (o.canMoveTo(s)) {
                next.add(s);
            }
        }
        m.put("nextStatuses", next);
        return m;
    }
}
