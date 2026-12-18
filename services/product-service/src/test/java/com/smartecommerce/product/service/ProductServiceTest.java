package com.smartecommerce.product.service;

import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.product.api.ProductRequest;
import com.smartecommerce.product.api.ProductResponse;
import com.smartecommerce.product.domain.ProductEntity;
import com.smartecommerce.product.domain.ProductRepository;
import com.smartecommerce.product.domain.SellerAccountStateRepository;
import com.smartecommerce.product.domain.SellerAccountState;
import com.smartecommerce.product.outbox.OutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProductServiceTest {

    private ProductRepository productRepository;
    private OutboxRepository outboxRepository;
    private ProductService productService;
    private SellerAccountStateRepository sellerStates;

    @BeforeEach
    void setUp() {
        productRepository = mock(ProductRepository.class);
        outboxRepository = mock(OutboxRepository.class);
        sellerStates = mock(SellerAccountStateRepository.class);
        productService = new ProductService(
                productRepository,
                outboxRepository,
                JsonMapper.builder().build(),
                sellerStates
        );
    }

    @Test
    void sellerCreatesProductWithTrustedSellerId() {
        ProductEntity saved = new ProductEntity(
                "product-100", "seller-100", "Keyboard",
                "Mechanical keyboard", new BigDecimal("49.99"));
        when(productRepository.saveAndFlush(any(ProductEntity.class)))
                .thenReturn(saved);

        ProductResponse response = productService.create(
                "seller-100",
                new ProductRequest("Keyboard", "Mechanical keyboard",
                        new BigDecimal("49.99")));

        assertEquals("seller-100", response.sellerId());
    }

    @Test
    void anotherSellerCannotUpdateProduct() {
        ProductEntity product = new ProductEntity(
                "product-200", "seller-a", "Mouse",
                "Wireless mouse", new BigDecimal("25.00"));
        when(productRepository.findById("product-200"))
                .thenReturn(Optional.of(product));

        assertThrows(ProductNotFoundException.class,
                () -> productService.update(
                        "seller-b",
                        RoleConstants.ROLE_SELLER,
                        "product-200",
                        new ProductRequest("Changed", null,
                                new BigDecimal("30.00"))));
    }

    @Test
    void publicSearchUsesActivePaginationAndTotal() {
        ProductEntity product = new ProductEntity(
                "product-300", "seller-a", "Laptop",
                null, new BigDecimal("999.99"));
        when(productRepository.findAll(ArgumentMatchers.<Specification<ProductEntity>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(product), Pageable.ofSize(20), 1));

        var response = productService.search(
                "lap", null, null, 0, 20, "price,asc");

        assertEquals(1, response.totalElements());
        assertEquals("Laptop", response.content().getFirst().name());
    }

    @Test
    void publicDetailHidesSuspendedSellersProducts() {
        ProductEntity product = new ProductEntity("product", "seller", "Name", null, BigDecimal.ONE);
        SellerAccountState state = mock(SellerAccountState.class);
        when(productRepository.findById("product")).thenReturn(Optional.of(product));
        when(sellerStates.findById("seller")).thenReturn(Optional.of(state));
        when(state.getStatus()).thenReturn("SUSPENDED", "ACTIVE");
        assertThrows(ProductNotFoundException.class, () -> productService.getPublic("product"));
        assertEquals("product", productService.getPublic("product").id());
    }
}
