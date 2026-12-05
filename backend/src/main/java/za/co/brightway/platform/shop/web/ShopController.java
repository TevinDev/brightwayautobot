package za.co.brightway.platform.shop.web;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.shop.service.ShopService;

/** Authenticated, tenant-scoped shop API for business owners. */
@RestController
@RequestMapping("/api/v1/businesses/{id}/shop")
public class ShopController {

    public record PasswordRequest(String password) {
    }

    public record StatusRequest(String status) {
    }

    private final ShopService shop;

    public ShopController(ShopService shop) {
        this.shop = shop;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> overview(@PathVariable UUID id) {
        return ResponseEntity.ok(shop.overview(id));
    }

    @PutMapping("/settings")
    public ResponseEntity<Map<String, Object>> settings(@PathVariable UUID id,
                                                        @RequestBody ShopService.SettingsRequest request) {
        return ResponseEntity.ok(shop.updateSettings(id, request));
    }

    @PutMapping("/bank")
    public ResponseEntity<Map<String, Object>> bank(@PathVariable UUID id, @RequestBody ShopService.BankRequest request) {
        return ResponseEntity.ok(shop.saveBank(id, request));
    }

    @PostMapping("/bank/remove")
    public ResponseEntity<Map<String, Object>> removeBank(@PathVariable UUID id, @RequestBody PasswordRequest request) {
        return ResponseEntity.ok(shop.removeBank(id, request.password()));
    }

    @GetMapping("/products")
    public ResponseEntity<List<Map<String, Object>>> products(@PathVariable UUID id) {
        return ResponseEntity.ok(shop.listProducts(id));
    }

    @PostMapping("/products")
    public ResponseEntity<Map<String, Object>> createProduct(@PathVariable UUID id,
                                                             @RequestBody ShopService.ProductRequest request) {
        return ResponseEntity.ok(shop.createProduct(id, request));
    }

    @PutMapping("/products/{productId}")
    public ResponseEntity<Map<String, Object>> updateProduct(@PathVariable UUID id, @PathVariable UUID productId,
                                                             @RequestBody ShopService.ProductRequest request) {
        return ResponseEntity.ok(shop.updateProduct(id, productId, request));
    }

    @DeleteMapping("/products/{productId}")
    public ResponseEntity<Map<String, Object>> removeProduct(@PathVariable UUID id, @PathVariable UUID productId) {
        return ResponseEntity.ok(shop.removeProduct(id, productId));
    }

    @GetMapping("/orders")
    public ResponseEntity<List<Map<String, Object>>> orders(@PathVariable UUID id,
                                                            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(shop.listOrders(id, status));
    }

    @GetMapping("/orders/{orderId}")
    public ResponseEntity<Map<String, Object>> order(@PathVariable UUID id, @PathVariable UUID orderId) {
        return ResponseEntity.ok(shop.getOrder(id, orderId));
    }

    @PostMapping("/orders/{orderId}/status")
    public ResponseEntity<Map<String, Object>> status(@PathVariable UUID id, @PathVariable UUID orderId,
                                                      @RequestBody StatusRequest request) {
        return ResponseEntity.ok(shop.changeStatus(id, orderId, request.status()));
    }
}
