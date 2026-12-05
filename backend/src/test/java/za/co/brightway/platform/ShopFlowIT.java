package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

/** Online shop: plan gating, owner bank details, public checkout with EFT, order management, isolation. */
class ShopFlowIT extends ApiTestSupport {

    private static final String ECOMMERCE_PLAN = "40000000-0000-0000-0000-000000000004";
    private static final String ACCOUNT = "62123456789";

    @Autowired
    JdbcTemplate jdbc;

    private String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private void subscribeToEcommerce(Owner owner) {
        Instant now = Instant.now();
        jdbc.update("INSERT INTO subscriptions (id, business_id, plan_id, status, price_cents, started_at, "
                        + "current_period_start, current_period_end, source) VALUES (?, ?, ?, 'ACTIVE', 49900, ?, ?, ?, 'ADMIN')",
                UUID.randomUUID(), UUID.fromString(owner.businessId()), UUID.fromString(ECOMMERCE_PLAN),
                java.sql.Timestamp.from(now), java.sql.Timestamp.from(now),
                java.sql.Timestamp.from(now.plus(30, ChronoUnit.DAYS)));
    }

    private ResponseEntity<Map> publicCall(HttpMethod method, String url, Object body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        return rest.exchange(url, method, new HttpEntity<>(body, h), Map.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> list(String url, Owner who) {
        return rest.exchange(url, HttpMethod.GET, new HttpEntity<>(who.headers()), List.class).getBody();
    }

    private Map<String, Object> bankRequest(String password) {
        return Map.of("bankName", "Capitec", "accountHolder", "Kasi Kitchen (Pty) Ltd", "accountNumber", "6212 3456 789",
                "branchCode", "470010", "accountType", "business", "password", password);
    }

    private Map<String, Object> openSettings() {
        return Map.of("enabled", true, "collectionEnabled", true, "deliveryEnabled", true, "deliveryFeeCents", 3000,
                "deliveryNote", "Soweto only", "minOrderCents", 2000, "eftEnabled", true, "cashEnabled", false);
    }

    @Test
    @SuppressWarnings("unchecked")
    void ownerSetsUpShop_shopperPaysByEftIntoOwnersAccount_ownerManagesOrder() {
        Owner owner = newOwner("Kasi Kitchen " + unique(), "RESTAURANT");
        Map<String, Object> site = createAndPublishSite(owner, "salon-beauty");
        String sub = (String) site.get("subdomain");
        String shopUrl = biz(owner) + "/shop";
        String publicUrl = "/api/v1/public/shops/" + sub;

        // The Starter plan (the default for unsubscribed businesses) has no shop
        Map<String, Object> overview = call(HttpMethod.GET, shopUrl, owner, null).getBody();
        assertThat(overview.get("available")).isEqualTo(false);
        assertThat(status(call(HttpMethod.PUT, shopUrl + "/settings", owner,
                Map.of("enabled", true, "collectionEnabled", true, "cashEnabled", true)))).isEqualTo(402);
        subscribeToEcommerce(owner);
        assertThat(call(HttpMethod.GET, shopUrl, owner, null).getBody().get("available")).isEqualTo(true);

        // EFT can't be offered before bank details exist
        assertThat(call(HttpMethod.PUT, shopUrl + "/settings", owner, openSettings()).getBody().get("code"))
                .isEqualTo("BANK_REQUIRED");

        // Bank details need the owner's password; a wrong one is a 400 (never a sign-out 401)
        ResponseEntity<Map> wrong = call(HttpMethod.PUT, shopUrl + "/bank", owner, bankRequest("not-my-password"));
        assertThat(status(wrong)).isEqualTo(400);
        assertThat(wrong.getBody().get("code")).isEqualTo("WRONG_PASSWORD");
        assertThat(status(call(HttpMethod.PUT, shopUrl + "/bank", owner,
                Map.of("bankName", "Capitec", "accountHolder", "K", "accountNumber", "12", "branchCode", "470010",
                        "accountType", "SAVINGS", "password", "correct-horse-battery")))).isEqualTo(400);

        Map<String, Object> saved = call(HttpMethod.PUT, shopUrl + "/bank", owner, bankRequest("correct-horse-battery")).getBody();
        Map<String, Object> bank = (Map<String, Object>) saved.get("bank");
        assertThat(bank.get("configured")).isEqualTo(true);
        assertThat(bank.get("accountNumberMasked")).isEqualTo("•••• 6789");
        assertThat(bank.get("accountType")).isEqualTo("BUSINESS");
        assertThat(bank).doesNotContainKey("accountNumber");
        assertThat((List<?>) saved.get("bankHistory")).hasSize(1);
        verify(mail, atLeastOnce()).send(eq(owner.email()), eq("Your shop bank details changed"), contains("6789"));

        // Stored encrypted, never in plain text
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT bank_account_number, bank_account_holder FROM shop_settings WHERE business_id = ?",
                UUID.fromString(owner.businessId()));
        assertThat((String) row.get("bank_account_number")).doesNotContain(ACCOUNT).isNotBlank();
        assertThat((String) row.get("bank_account_holder")).doesNotContain("Kasi");

        // Products
        Map<String, Object> stew = call(HttpMethod.POST, shopUrl + "/products", owner, Map.of(
                "name", "Beef stew", "description", "With potatoes and greens", "category", "Meals",
                "priceCents", 7500)).getBody();
        Map<String, Object> vetkoek = call(HttpMethod.POST, shopUrl + "/products", owner, Map.of(
                "name", "Vetkoek", "priceCents", 2500, "inStock", false)).getBody();
        assertThat(status(call(HttpMethod.POST, shopUrl + "/products", owner, Map.of("name", "No price")))).isEqualTo(400);
        assertThat(status(call(HttpMethod.POST, shopUrl + "/products", owner,
                Map.of("name", "Bad picture", "priceCents", 100, "imageAssetIds", List.of(UUID.randomUUID().toString())))))
                .isEqualTo(400);

        // Closed until the owner opens it
        assertThat(status(publicCall(HttpMethod.GET, publicUrl, null))).isEqualTo(404);
        assertThat(status(call(HttpMethod.PUT, shopUrl + "/settings", owner, openSettings()))).isEqualTo(200);

        // Public catalogue: products and options, but no bank details before ordering
        ResponseEntity<Map> catalogue = publicCall(HttpMethod.GET, publicUrl, null);
        assertThat(status(catalogue)).isEqualTo(200);
        assertThat((List<?>) catalogue.getBody().get("products")).hasSize(2);
        assertThat(catalogue.getBody().toString()).doesNotContain(ACCOUNT).doesNotContain("470010");

        Map<String, Object> line = Map.of("productId", stew.get("id"), "quantity", 2);
        Map<String, Object> order = new java.util.HashMap<>(Map.of(
                "items", List.of(line), "customerName", "Lerato M", "customerPhone", "082 555 1234",
                "customerEmail", "lerato@example.co.za", "fulfilment", "DELIVERY",
                "deliveryAddress", "12 Vilakazi St, Orlando West", "paymentMethod", "EFT",
                "idempotencyKey", "order-" + unique()));

        // Sold-out products, empty carts, missing addresses and bot submissions are refused
        assertThat(status(publicCall(HttpMethod.POST, publicUrl + "/orders",
                with(order, "items", List.of(Map.of("productId", vetkoek.get("id"), "quantity", 1)))))).isEqualTo(409);
        assertThat(status(publicCall(HttpMethod.POST, publicUrl + "/orders", with(order, "items", List.of())))).isEqualTo(400);
        assertThat(status(publicCall(HttpMethod.POST, publicUrl + "/orders", with(order, "deliveryAddress", " ")))).isEqualTo(400);
        assertThat(status(publicCall(HttpMethod.POST, publicUrl + "/orders", with(order, "paymentMethod", "CASH")))).isEqualTo(400);
        assertThat(status(publicCall(HttpMethod.POST, publicUrl + "/orders", with(order, "website", "spam")))).isEqualTo(400);

        // Place the order: prices come from the server, delivery is added
        ResponseEntity<Map> placed = publicCall(HttpMethod.POST, publicUrl + "/orders", order);
        assertThat(status(placed)).isEqualTo(200);
        Map<String, Object> confirmation = placed.getBody();
        assertThat(confirmation.get("orderNumber")).isEqualTo(1001);
        assertThat(confirmation.get("subtotalCents")).isEqualTo(15000);
        assertThat(confirmation.get("deliveryCents")).isEqualTo(3000);
        assertThat(confirmation.get("totalCents")).isEqualTo(18000);
        Map<String, Object> pay = (Map<String, Object>) confirmation.get("bank");
        assertThat(pay.get("accountNumber")).isEqualTo(ACCOUNT);
        assertThat(pay.get("branchCode")).isEqualTo("470010");
        assertThat(pay.get("reference")).isEqualTo("ORDER1001");
        assertThat(pay.get("amountCents")).isEqualTo(18000);
        verify(mail, atLeastOnce()).send(eq(owner.email()), contains("New order 1001"), anyString());
        verify(mail, atLeastOnce()).send(eq("lerato@example.co.za"), contains("Your order 1001"), contains(ACCOUNT));

        // Retrying with the same key returns the same order; a new order gets the next number
        assertThat(publicCall(HttpMethod.POST, publicUrl + "/orders", order).getBody().get("orderNumber")).isEqualTo(1001);
        assertThat(publicCall(HttpMethod.POST, publicUrl + "/orders", with(order, "idempotencyKey", "order-" + unique()))
                .getBody().get("orderNumber")).isEqualTo(1002);

        // The confirmation link works with its token only
        String token = (String) confirmation.get("token");
        assertThat(publicCall(HttpMethod.GET, publicUrl + "/orders/" + token, null).getBody().get("orderNumber")).isEqualTo(1001);
        assertThat(status(publicCall(HttpMethod.GET, publicUrl + "/orders/" + "x".repeat(32), null))).isEqualTo(404);

        // Owner manages the order
        List<Map<String, Object>> orders = list(shopUrl + "/orders", owner);
        assertThat(orders).hasSize(2);
        Map<String, Object> first = orders.stream().filter(o -> Integer.valueOf(1001).equals(o.get("orderNumber"))).findFirst().orElseThrow();
        assertThat(first.get("customerPhone")).isEqualTo("+27825551234");
        assertThat(list(shopUrl + "/orders?status=NEW", owner)).hasSize(2);
        String orderId = (String) first.get("id");
        assertThat(call(HttpMethod.POST, shopUrl + "/orders/" + orderId + "/status", owner, Map.of("status", "PAID"))
                .getBody().get("paidAt")).isNotNull();
        assertThat(status(call(HttpMethod.POST, shopUrl + "/orders/" + orderId + "/status", owner,
                Map.of("status", "COMPLETED")))).isEqualTo(200);
        assertThat(status(call(HttpMethod.POST, shopUrl + "/orders/" + orderId + "/status", owner,
                Map.of("status", "PAID")))).isEqualTo(409);
        assertThat(call(HttpMethod.GET, shopUrl, owner, null).getBody().get("counts").toString()).contains("newOrders=1");

        // Another business sees none of it
        Owner rival = newOwner("Rival " + unique());
        assertThat(status(call(HttpMethod.GET, shopUrl, rival, null))).isEqualTo(404);
        assertThat(status(call(HttpMethod.GET, shopUrl + "/orders/" + orderId, rival, null))).isEqualTo(404);
        assertThat(status(call(HttpMethod.PUT, shopUrl + "/bank", rival, bankRequest("correct-horse-battery")))).isEqualTo(404);
        assertThat(status(call(HttpMethod.GET, biz(rival) + "/shop/orders/" + orderId, rival, null))).isEqualTo(404);

        // Removing the bank details needs the password, and EFT-only shops close
        assertThat(status(call(HttpMethod.POST, shopUrl + "/bank/remove", owner, Map.of("password", "nope")))).isEqualTo(400);
        Map<String, Object> removed = call(HttpMethod.POST, shopUrl + "/bank/remove", owner,
                Map.of("password", "correct-horse-battery")).getBody();
        assertThat(((Map<String, Object>) removed.get("bank")).get("configured")).isEqualTo(false);
        assertThat(removed.get("enabled")).isEqualTo(false);
        assertThat(status(publicCall(HttpMethod.GET, publicUrl, null))).isEqualTo(404);
    }

    private static Map<String, Object> with(Map<String, Object> base, String key, Object value) {
        Map<String, Object> copy = new java.util.HashMap<>(base);
        copy.put(key, value);
        if (!"idempotencyKey".equals(key)) {
            copy.remove("idempotencyKey");
        }
        return copy;
    }
}
