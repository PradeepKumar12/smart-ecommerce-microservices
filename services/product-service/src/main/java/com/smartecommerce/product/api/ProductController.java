package com.smartecommerce.product.api;

import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.product.service.ForbiddenException;
import com.smartecommerce.product.service.ProductService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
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

import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
@RequestMapping("/api")
public class ProductController {
    private static final Logger log = LoggerFactory.getLogger(ProductController.class);

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/products")
    public PageResponse<ProductResponse> search(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid pagination");
        }
        return productService.search(name, minPrice, maxPrice, page, size, sort);
    }

    @GetMapping("/products/{id}")
    public ProductResponse get(@PathVariable String id) {
        return productService.getPublic(id);
    }

    @PostMapping("/products")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<ProductResponse> create(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role,
            @Valid @RequestBody ProductRequest request) {
        requireRole(role, RoleConstants.ROLE_SELLER);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.create(sellerId, request));
    }

    @PutMapping("/products/{id}")
    @SecurityRequirement(name = "bearerAuth")
    public ProductResponse update(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role,
            @PathVariable String id,
            @Valid @RequestBody ProductRequest request) {
        if (!RoleConstants.ROLE_SELLER.equals(role)
                && !RoleConstants.ROLE_ADMIN.equals(role)) {
            throw new ForbiddenException("Insufficient permissions");
        }
        return productService.update(sellerId, role, id, request);
    }

    @DeleteMapping("/products/{id}")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<Void> delete(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role,
            @PathVariable String id) {
        if (!RoleConstants.ROLE_SELLER.equals(role)
                && !RoleConstants.ROLE_ADMIN.equals(role)) {
            throw new ForbiddenException("Insufficient permissions");
        }
        productService.delete(sellerId, role, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/seller/products")
    @SecurityRequirement(name = "bearerAuth")
    public PageResponse<ProductResponse> listOwn(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        requireRole(role, RoleConstants.ROLE_SELLER);
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid pagination");
        }
        return productService.listOwn(sellerId, page, size, sort);
    }

    @GetMapping("/admin/products")
    @SecurityRequirement(name = "bearerAuth")
    public PageResponse<ProductResponse> listAll(
            @RequestHeader("X-User-Role") String role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        requireRole(role, RoleConstants.ROLE_ADMIN);
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid pagination");
        }
        return productService.listAll(page, size, sort);
    }

    @PatchMapping("/admin/products/{id}/disable")
    @SecurityRequirement(name = "bearerAuth")
    public ProductResponse disable(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role,
            @PathVariable String id) {
        requireRole(role, RoleConstants.ROLE_ADMIN);
        ProductResponse product = productService.disable(sellerId, role, id);
        log.info("Admin product disable actor={} product={}", sellerId, id);
        return product;
    }

    @DeleteMapping("/admin/products/{id}")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<Void> adminDelete(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestHeader("X-User-Role") String role,
            @PathVariable String id) {
        requireRole(role, RoleConstants.ROLE_ADMIN);
        productService.delete(sellerId, role, id);
        log.info("Admin product delete actor={} product={}", sellerId, id);
        return ResponseEntity.noContent().build();
    }

    private void requireRole(String actualRole, String requiredRole) {
        if (!requiredRole.equals(actualRole)) {
            throw new ForbiddenException("Insufficient permissions");
        }
    }
}
