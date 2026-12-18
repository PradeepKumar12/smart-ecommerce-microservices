package com.smartecommerce.auth.user;

import com.smartecommerce.auth.api.AuthResponse;
import com.smartecommerce.auth.api.LoginRequest;
import com.smartecommerce.auth.api.RegisterRequest;
import com.smartecommerce.auth.api.SellerRegisterRequest;
import com.smartecommerce.auth.api.UserResponse;
import com.smartecommerce.auth.outbox.OutboxEntity;
import com.smartecommerce.auth.outbox.OutboxRepository;
import com.smartecommerce.auth.security.JwtService;
import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.UserRegistered;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OutboxRepository outboxRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JsonMapper jsonMapper;

    public AuthService(UserRepository userRepository,
                       OutboxRepository outboxRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       JsonMapper jsonMapper) {
        this.userRepository = userRepository;
        this.outboxRepository = outboxRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jsonMapper = jsonMapper;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        return registerInternal(
                request.email(),
                request.password(),
                RoleConstants.ROLE_CUSTOMER,
                null
        );
    }

    @Transactional
    public AuthResponse registerSeller(SellerRegisterRequest request) {
        return registerInternal(
                request.email(),
                request.password(),
                RoleConstants.ROLE_SELLER,
                request.storeName()
        );
    }

    private AuthResponse registerInternal(String email, String password,
                                          String role, String storeName) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new DuplicateEmailException("An account with this email already exists");
        }

        String userId = UUID.randomUUID().toString();
        UserEntity user = new UserEntity(
                userId,
                normalizedEmail,
                passwordEncoder.encode(password),
                role,
                storeName
        );
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateEmailException("An account with this email already exists");
        }

        UUID eventId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        EventEnvelope<UserRegistered> event = new EventEnvelope<>(
                eventId,
                EventTypes.USER_REGISTERED,
                Instant.now(),
                correlationId,
                1,
                new UserRegistered(userId, normalizedEmail, role)
        );
        String payload = jsonMapper.writeValueAsString(event);
        outboxRepository.save(new OutboxEntity(
                UUID.randomUUID().toString(),
                eventId.toString(),
                EventTypes.USER_REGISTERED,
                TopicConstants.USERS_TOPIC,
                payload
        ));

        UserResponse response = toResponse(user);
        return new AuthResponse(jwtService.generateToken(userId, role), response);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        UserEntity user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException(
                        "Invalid email or password"));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())
                || user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BadCredentialsException("Invalid email or password");
        }
        String token = jwtService.generateToken(user.getId(), user.getRole());
        return new AuthResponse(token, toResponse(user));
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(String userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toResponse(user);
    }

    private UserResponse toResponse(UserEntity user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.getStoreName()
        );
    }
}
