package com.smartecommerce.gateway.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtValidatorTest {

    private static final String SECRET =
            "phase-three-gateway-secret-key-32-bytes-minimum";

    private JwtValidator jwtValidator;
    private SecretKey key;

    @BeforeEach
    void setUp() {
        jwtValidator = new JwtValidator(SECRET);
        jwtValidator.validateSecret();
        key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void rejectsTamperedToken() {
        String token = Jwts.builder()
                .subject("user-100")
                .claim("role", "ROLE_CUSTOMER")
                .signWith(key)
                .compact();

        assertThrows(JwtException.class,
                () -> jwtValidator.validate(token + "tampered"));
    }

    @Test
    void rejectsExpiredToken() {
        String token = Jwts.builder()
                .subject("user-100")
                .claim("role", "ROLE_CUSTOMER")
                .issuedAt(Date.from(Instant.now().minusSeconds(120)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(key)
                .compact();

        assertThrows(JwtException.class,
                () -> jwtValidator.validate(token));
    }
}
