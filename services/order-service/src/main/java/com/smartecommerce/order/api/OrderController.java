package com.smartecommerce.order.api;

import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.order.model.OrderModels.CartItem;
import com.smartecommerce.order.model.OrderModels.Order;
import com.smartecommerce.order.model.OrderModels.Page;
import com.smartecommerce.order.model.OrderModels.Sales;
import com.smartecommerce.order.model.OrderModels.SellerOrder;
import com.smartecommerce.order.model.OrderModels.Status;
import com.smartecommerce.order.service.OrderException;
import com.smartecommerce.order.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@SecurityRequirement(name = "bearerAuth")
public class OrderController {
    private static final Logger log = LoggerFactory.getLogger(OrderController.class);
    public record AddItem(@NotBlank String productId, @Min(1) @Max(10000) int quantity) {}
    public record Quantity(@Min(1) @Max(10000) int quantity) {}
    public record ChangeStatus(@NotNull Status status) {}

    private final OrderService service;
    public OrderController(OrderService service) { this.service = service; }

    @GetMapping("/cart")
    public List<CartItem> cart(@RequestHeader("X-User-Id") String user,
                               @RequestHeader("X-User-Role") String role) {
        role(role, RoleConstants.ROLE_CUSTOMER);
        return service.cart(user);
    }

    @PostMapping("/cart/items")
    public ResponseEntity<Void> add(@RequestHeader("X-User-Id") String user,
                                    @RequestHeader("X-User-Role") String role,
                                    @Valid @RequestBody AddItem item) {
        role(role, RoleConstants.ROLE_CUSTOMER);
        service.add(user, item.productId(), item.quantity());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PutMapping("/cart/items/{productId}")
    public ResponseEntity<Void> update(@RequestHeader("X-User-Id") String user,
                                       @RequestHeader("X-User-Role") String role,
                                       @PathVariable String productId,
                                       @Valid @RequestBody Quantity quantity) {
        role(role, RoleConstants.ROLE_CUSTOMER);
        service.update(user, productId, quantity.quantity());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/cart/items/{productId}")
    public ResponseEntity<Void> remove(@RequestHeader("X-User-Id") String user,
                                       @RequestHeader("X-User-Role") String role,
                                       @PathVariable String productId) {
        role(role, RoleConstants.ROLE_CUSTOMER);
        service.remove(user, productId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/orders/checkout")
    public ResponseEntity<Order> checkout(@RequestHeader("X-User-Id") String user,
            @RequestHeader("X-User-Role") String role,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlation) {
        role(role, RoleConstants.ROLE_CUSTOMER);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.checkout(user, correlation));
    }

    @GetMapping("/orders")
    public Page<Order> history(@RequestHeader("X-User-Id") String user,
            @RequestHeader("X-User-Role") String role,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        role(role, RoleConstants.ROLE_CUSTOMER);
        return service.history(user, page, size);
    }

    @GetMapping("/orders/{id}")
    public Order details(@RequestHeader("X-User-Id") String user,
                         @RequestHeader("X-User-Role") String role, @PathVariable String id) {
        role(role, RoleConstants.ROLE_CUSTOMER);
        return service.details(user, id);
    }

    @PostMapping("/orders/{id}/cancel")
    public Order cancel(@RequestHeader("X-User-Id") String user,
                        @RequestHeader("X-User-Role") String role, @PathVariable String id,
                        @RequestHeader(value = "X-Correlation-Id", required = false) String correlation) {
        role(role, RoleConstants.ROLE_CUSTOMER);
        return service.cancel(user, id, correlation);
    }

    @PatchMapping("/admin/orders/{id}/status")
    public Order status(@RequestHeader("X-User-Id") String actor,
                        @RequestHeader("X-User-Role") String role, @PathVariable String id,
                        @Valid @RequestBody ChangeStatus change,
                        @RequestHeader(value = "X-Correlation-Id", required = false) String correlation) {
        role(role, RoleConstants.ROLE_ADMIN);
        Order order = service.advance(id, change.status(), correlation);
        log.info("Admin order status change actor={} order={} status={}", actor, id, change.status());
        return order;
    }

    @GetMapping("/admin/orders")
    public Page<Order> adminOrders(@RequestHeader("X-User-Role") String role,
            @RequestParam(required = false) Status status, @RequestParam(required = false) Boolean paid,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        role(role, RoleConstants.ROLE_ADMIN);
        return service.adminOrders(status, paid, page, size);
    }

    @GetMapping("/seller/sales")
    public Sales sales(@RequestHeader("X-User-Id") String seller,
                       @RequestHeader("X-User-Role") String role) {
        role(role, RoleConstants.ROLE_SELLER);
        return service.sales(seller);
    }

    @GetMapping("/seller/orders")
    public Page<SellerOrder> sellerOrders(@RequestHeader("X-User-Id") String seller,
            @RequestHeader("X-User-Role") String role,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        role(role, RoleConstants.ROLE_SELLER);
        return service.sellerOrders(seller, page, size);
    }

    @GetMapping("/admin/sales")
    public Sales platformSales(@RequestHeader("X-User-Role") String role) {
        role(role, RoleConstants.ROLE_ADMIN);
        return service.platformSales();
    }

    private void role(String actual, String required) {
        if (!required.equals(actual)) throw new OrderException(OrderException.Kind.FORBIDDEN, "Insufficient permissions");
    }
}
