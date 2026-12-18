package com.smartecommerce.auth.user;

import com.smartecommerce.auth.outbox.OutboxEntity;
import com.smartecommerce.auth.outbox.OutboxRepository;
import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.AccountStatusChanged;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AdminUserService {
    private final UserRepository users;
    private final OutboxRepository outbox;
    private final JsonMapper json;

    public record AdminUser(String id, String email, String role, String storeName, AccountStatus status) {}
    public record Page(List<AdminUser> content, int page, int size, long totalElements, int totalPages) {}

    public AdminUserService(UserRepository users, OutboxRepository outbox, JsonMapper json) {
        this.users = users;
        this.outbox = outbox;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Page list(String role, AccountStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid pagination");
        List<String> roles = role == null ? List.of(RoleConstants.ROLE_CUSTOMER, RoleConstants.ROLE_SELLER)
                : List.of(managedRole(role));
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id")));
        var result = status == null ? users.findByRoleIn(roles, pageable)
                : users.findByRoleInAndAccountStatus(roles, status, pageable);
        return new Page(result.getContent().stream().map(AdminUserService::response).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminUser get(String id) {
        return response(managed(users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"))));
    }

    @Transactional
    public AdminUser changeStatus(String actor, String id, AccountStatus status, UUID correlationId) {
        if (actor == null || actor.isBlank() || status == null || correlationId == null) {
            throw new IllegalArgumentException("Invalid account status request");
        }
        if (actor.equals(id)) throw new AccountConflictException("Cannot change own account status");
        UserEntity user = managed(users.lockById(id).orElseThrow(() -> new ResourceNotFoundException("User not found")));
        if (user.getAccountStatus() == status) return response(user);
        user.changeStatus(status);
        UUID eventId = UUID.randomUUID();
        var event = new EventEnvelope<>(eventId, EventTypes.ACCOUNT_STATUS_CHANGED, Instant.now(), correlationId, 1,
                new AccountStatusChanged(user.getId(), user.getRole(), status.name(), user.getStatusRevision()));
        outbox.save(new OutboxEntity(UUID.randomUUID().toString(), eventId.toString(),
                event.eventType(), TopicConstants.USERS_TOPIC, json.writeValueAsString(event)));
        return response(user);
    }

    private static String managedRole(String role) {
        if (!RoleConstants.ROLE_CUSTOMER.equals(role) && !RoleConstants.ROLE_SELLER.equals(role)) {
            throw new IllegalArgumentException("Invalid managed role");
        }
        return role;
    }

    private static UserEntity managed(UserEntity user) {
        if (!RoleConstants.ROLE_CUSTOMER.equals(user.getRole()) && !RoleConstants.ROLE_SELLER.equals(user.getRole())) {
            throw new ResourceNotFoundException("User not found");
        }
        return user;
    }

    private static AdminUser response(UserEntity user) {
        return new AdminUser(user.getId(), user.getEmail(), user.getRole(), user.getStoreName(), user.getAccountStatus());
    }
}
