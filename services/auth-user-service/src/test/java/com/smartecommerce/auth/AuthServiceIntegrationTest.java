package com.smartecommerce.auth;

import com.smartecommerce.auth.api.AuthResponse;
import com.smartecommerce.auth.api.LoginRequest;
import com.smartecommerce.auth.api.RegisterRequest;
import com.smartecommerce.auth.api.SellerRegisterRequest;
import com.smartecommerce.auth.user.AuthService;
import com.smartecommerce.auth.user.DuplicateEmailException;
import com.smartecommerce.contracts.RoleConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class AuthServiceIntegrationTest {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("auth_user_db")
            .withUsername("auth")
            .withPassword("auth");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
        registry.add("jwt.secret", () ->
                "phase-three-auth-service-secret-key-32-bytes");
        registry.add("admin.email", () -> "");
        registry.add("admin.password", () -> "");
        registry.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
    }

    @Autowired
    private AuthService authService;

    @Test
    void registersCustomerAndRejectsDuplicateEmail() {
        String email = "customer-" + System.nanoTime() + "@example.com";
        AuthResponse registered = authService.register(
                new RegisterRequest(email, "Password123"));

        assertNotNull(registered.token());
        assertEquals(RoleConstants.ROLE_CUSTOMER, registered.user().role());
        assertThrows(DuplicateEmailException.class,
                () -> authService.register(
                        new RegisterRequest(email, "AnotherPass123")));
    }

    @Test
    void registersSellerAndLogsIn() {
        String email = "seller-" + System.nanoTime() + "@example.com";
        AuthResponse registered = authService.registerSeller(
                new SellerRegisterRequest(
                        email,
                        "SellerPass123",
                        "Interview Electronics"));

        assertEquals(RoleConstants.ROLE_SELLER, registered.user().role());
        assertEquals("Interview Electronics", registered.user().storeName());

        AuthResponse login = authService.login(
                new LoginRequest(email, "SellerPass123"));
        assertNotNull(login.token());
    }
}
