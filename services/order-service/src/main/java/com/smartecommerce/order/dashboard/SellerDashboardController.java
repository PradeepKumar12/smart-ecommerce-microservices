package com.smartecommerce.order.dashboard;

import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.order.model.OrderModels.Sales;
import com.smartecommerce.order.service.OrderException;
import com.smartecommerce.order.service.OrderService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "bearerAuth")
public class SellerDashboardController {
    public record Dashboard(InventoryDashboardClient.StockPage stock,
                            InventoryDashboardClient.StockPage lowStock, Sales sales) {}
    private final OrderService orders;
    private final InventoryDashboardClient inventory;

    public SellerDashboardController(OrderService orders, InventoryDashboardClient inventory) {
        this.orders = orders;
        this.inventory = inventory;
    }

    @GetMapping("/api/seller/dashboard")
    public Dashboard dashboard(@RequestHeader("X-User-Id") String seller,
            @RequestHeader("X-User-Role") String role,
            @RequestHeader("Authorization") String authorization) {
        if (!RoleConstants.ROLE_SELLER.equals(role)) {
            throw new OrderException(OrderException.Kind.FORBIDDEN, "Insufficient permissions");
        }
        Sales sales = orders.sales(seller);
        return new Dashboard(inventory.stock(seller, authorization, false),
                inventory.stock(seller, authorization, true), sales);
    }
}
