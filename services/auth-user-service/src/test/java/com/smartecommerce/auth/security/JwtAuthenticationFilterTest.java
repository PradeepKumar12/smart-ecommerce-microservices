package com.smartecommerce.auth.security;

import com.smartecommerce.auth.user.AccountStatus;
import com.smartecommerce.auth.user.UserEntity;
import com.smartecommerce.auth.user.UserRepository;
import io.jsonwebtoken.Claims;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {
    @Test
    void inactiveAccountDoesNotAuthenticateEvenWithValidToken() throws Exception {
        JwtService jwt = mock(JwtService.class);
        UserRepository users = mock(UserRepository.class);
        Claims claims = mock(Claims.class);
        when(jwt.parseClaims("valid")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("seller");
        when(claims.get("role", String.class)).thenReturn("ROLE_SELLER");
        UserEntity user = new UserEntity("seller", "seller@example.test", "hash", "ROLE_SELLER", "store");
        user.changeStatus(AccountStatus.SUSPENDED);
        when(users.findById("seller")).thenReturn(Optional.of(user));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid");
        try {
            new JwtAuthenticationFilter(jwt, users).doFilter(request, new MockHttpServletResponse(),
                    (req, res) -> assertNull(SecurityContextHolder.getContext().getAuthentication()));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
