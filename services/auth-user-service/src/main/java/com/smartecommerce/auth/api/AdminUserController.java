package com.smartecommerce.auth.api;

import com.smartecommerce.auth.user.AccountStatus;
import com.smartecommerce.auth.user.AdminUserService;
import java.util.UUID;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
@RequestMapping("/api/admin/users")
@SecurityRequirement(name = "bearerAuth")
public class AdminUserController {
    private static final Logger log = LoggerFactory.getLogger(AdminUserController.class);
    private final AdminUserService users;

    public AdminUserController(AdminUserService users) {
        this.users = users;
    }

    @GetMapping
    public AdminUserService.Page list(@RequestParam(required = false) String role,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return users.list(role, status, page, size);
    }

    @GetMapping("/{id}")
    public AdminUserService.AdminUser get(@PathVariable String id) {
        return users.get(id);
    }

    @PatchMapping("/{id}/{action}")
    public AdminUserService.AdminUser change(@PathVariable String id, @PathVariable String action,
            Authentication actor, @RequestHeader(value = "X-Correlation-Id", required = false) String correlation) {
        AccountStatus target = switch (action) {
            case "enable" -> AccountStatus.ACTIVE;
            case "disable" -> AccountStatus.DISABLED;
            case "suspend" -> AccountStatus.SUSPENDED;
            default -> throw new IllegalArgumentException("Invalid account action");
        };
        UUID correlationId = correlation == null || correlation.isBlank() ? UUID.randomUUID() : UUID.fromString(correlation);
        AdminUserService.AdminUser user = users.changeStatus(actor.getName(), id, target, correlationId);
        log.info("Admin account status request actor={} user={} status={} correlationId={}",
                actor.getName(), id, target, correlationId);
        return user;
    }
}
