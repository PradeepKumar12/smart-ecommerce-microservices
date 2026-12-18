package com.smartecommerce.product.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.events.AccountStatusChanged;
import com.smartecommerce.product.event.AccountStatusProjector;
import com.smartecommerce.product.service.ProductNotFoundException;
import com.smartecommerce.product.service.ProductService;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@Tag("Layer1")
class ProductRepositoryL1Test {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("product_db")
            .withUsername("product")
            .withPassword("product");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private ProductRepository productRepository;
    @Autowired private ProductService products;
    @Autowired private AccountStatusProjector projector;
    @Autowired private JsonMapper json;

    @Test
    void savesAndFindsProductById() {
        ProductEntity product = new ProductEntity(
                "product-repository-100",
                "seller-100",
                "Camera",
                "Mirrorless camera",
                new BigDecimal("799.99"));

        productRepository.saveAndFlush(product);

        assertTrue(productRepository.findById("product-repository-100").isPresent());
        assertEquals("seller-100",
                productRepository.findById("product-repository-100")
                        .orElseThrow().getSellerId());
    }

    @Test
    void sellerStatusProjectionHidesProductsAndIgnoresOlderEvents() {
        String id = UUID.randomUUID().toString();
        String seller = UUID.randomUUID().toString();
        String name = "Camera-" + id;
        productRepository.saveAndFlush(new ProductEntity(id, seller, name, null, BigDecimal.TEN));
        var suspended = new EventEnvelope<>(UUID.randomUUID(), EventTypes.ACCOUNT_STATUS_CHANGED,
                Instant.now(), UUID.randomUUID(), 1, new AccountStatusChanged(seller, "ROLE_SELLER", "SUSPENDED", 2));
        projector.receive(json.writeValueAsString(suspended));
        assertThrows(ProductNotFoundException.class, () -> products.getPublic(id));
        assertEquals(0, products.search(name, null, null, 0, 20, null).totalElements());
        var stale = new EventEnvelope<>(UUID.randomUUID(), EventTypes.ACCOUNT_STATUS_CHANGED,
                Instant.now(), UUID.randomUUID(), 1, new AccountStatusChanged(seller, "ROLE_SELLER", "ACTIVE", 1));
        projector.receive(json.writeValueAsString(stale));
        assertThrows(ProductNotFoundException.class, () -> products.getPublic(id));
        var active = new EventEnvelope<>(UUID.randomUUID(), EventTypes.ACCOUNT_STATUS_CHANGED,
                Instant.now(), UUID.randomUUID(), 1, new AccountStatusChanged(seller, "ROLE_SELLER", "ACTIVE", 3));
        projector.receive(json.writeValueAsString(active));
        assertEquals(id, products.getPublic(id).id());
        assertEquals(1, products.search(name, null, null, 0, 20, null).totalElements());
    }
}
