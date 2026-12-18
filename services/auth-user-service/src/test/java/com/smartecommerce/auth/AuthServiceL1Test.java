package com.smartecommerce.auth;

import com.smartecommerce.auth.api.AuthResponse;
import com.smartecommerce.auth.api.LoginRequest;
import com.smartecommerce.auth.api.RegisterRequest;
import com.smartecommerce.auth.api.SellerRegisterRequest;
import com.smartecommerce.auth.user.AuthService;
import com.smartecommerce.auth.user.DuplicateEmailException;
import com.smartecommerce.auth.user.AdminUserService;
import com.smartecommerce.auth.user.AccountStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.UUID;
import com.smartecommerce.contracts.RoleConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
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
@Tag("Layer1")
class AuthServiceL1Test {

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
    @Autowired private AdminUserService adminUsers;
    @Autowired private JdbcTemplate db;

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

    @Test
    void disablingSellerCommitsStatusAndOutboxTogether() {
        String email = "inactive-" + UUID.randomUUID() + "@example.test";
        AuthResponse registered = authService.registerSeller(
                new SellerRegisterRequest(email, "SellerPass123", "Shop"));
        String id = registered.user().id();
        adminUsers.changeStatus("admin", id, AccountStatus.DISABLED, UUID.randomUUID());
        assertThrows(BadCredentialsException.class, () -> authService.login(new LoginRequest(email, "SellerPass123")));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE event_type=? AND payload LIKE ?",
                Integer.class, "AccountStatusChanged", "%" + id + "%"));
        adminUsers.changeStatus("admin", id, AccountStatus.ACTIVE, UUID.randomUUID());
        assertNotNull(authService.login(new LoginRequest(email, "SellerPass123")).token());
    }
}
