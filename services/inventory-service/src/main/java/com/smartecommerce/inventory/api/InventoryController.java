package com.smartecommerce.inventory.api;

import com.smartecommerce.inventory.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
@RequestMapping("/api")
public class InventoryController {
    private static final Logger log = LoggerFactory.getLogger(InventoryController.class);
    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PutMapping("/seller/stock/{productId}")
    public StockResponse setStock(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role,
            @PathVariable String productId,
            @Valid @RequestBody StockRequest request) {
        StockResponse result = inventoryService.setStock(
                sellerId, role, productId, request.availableQuantity());
        if ("ROLE_ADMIN".equals(role)) log.info("Admin stock adjustment actor={} product={}", sellerId, productId);
        return result;
    }

    @GetMapping("/seller/stock/{productId}")
    public StockResponse viewOwnStock(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role,
            @PathVariable String productId) {
        return inventoryService.viewOwnStock(sellerId, role, productId);
    }

    @GetMapping("/seller/stock")
    public List<StockResponse> listOwnStock(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role) {
        return inventoryService.listOwnStock(sellerId, role);
    }

    @GetMapping("/seller/stock/low")
    public List<StockResponse> listLowStock(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role) {
        return inventoryService.listLowStock(sellerId, role);
    }

    @GetMapping("/admin/stock")
    public List<StockResponse> listAll(
            @RequestHeader("X-User-Role") String role) {
        return inventoryService.listAll(role);
    }

    @GetMapping("/admin/inventory")
    public InventoryService.StockPage monitor(@RequestHeader("X-User-Role") String role,
            @RequestParam(required = false) String sellerId, @RequestParam(required = false) Integer maxQuantity,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return inventoryService.monitor(role, sellerId, maxQuantity, page, size);
    }
}
