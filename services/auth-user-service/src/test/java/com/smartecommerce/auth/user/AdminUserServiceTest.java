package com.smartecommerce.auth.user;

import com.smartecommerce.auth.api.LoginRequest;
import com.smartecommerce.auth.outbox.OutboxRepository;
import com.smartecommerce.auth.security.JwtService;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminUserServiceTest {
    @Test
    void statusChangeWritesEventAndRejectsSelfChange() {
        UserRepository users = mock(UserRepository.class);
        OutboxRepository outbox = mock(OutboxRepository.class);
        var service = new AdminUserService(users, outbox, JsonMapper.builder().build());
        UserEntity seller = new UserEntity("seller", "seller@example.test", "hash", "ROLE_SELLER", "store");
        when(users.lockById("seller")).thenReturn(Optional.of(seller));
        assertEquals(AccountStatus.SUSPENDED,
                service.changeStatus("admin", "seller", AccountStatus.SUSPENDED, UUID.randomUUID()).status());
        assertEquals(1, seller.getStatusRevision());
        verify(outbox).save(any());
        service.changeStatus("admin", "seller", AccountStatus.SUSPENDED, UUID.randomUUID());
        verify(outbox, times(1)).save(any());
        assertThrows(AccountConflictException.class,
                () -> service.changeStatus("admin", "admin", AccountStatus.DISABLED, UUID.randomUUID()));
    }

    @Test
    void disabledUserCannotLogInWithCorrectPassword() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        UserEntity user = new UserEntity("customer", "customer@example.test", "hash", "ROLE_CUSTOMER", null);
        user.changeStatus(AccountStatus.DISABLED);
        when(users.findByEmail("customer@example.test")).thenReturn(Optional.of(user));
        when(encoder.matches("password", "hash")).thenReturn(true);
        var service = new AuthService(users, mock(OutboxRepository.class), encoder,
                mock(JwtService.class), JsonMapper.builder().build());
        assertThrows(BadCredentialsException.class,
                () -> service.login(new LoginRequest("customer@example.test", "password")));
    }
}
