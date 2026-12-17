package com.smartecommerce.auth.admin;

import com.smartecommerce.auth.user.UserEntity;
import com.smartecommerce.auth.user.UserRepository;
import com.smartecommerce.contracts.RoleConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.UUID;

@Component
public class AdminStartupInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public AdminStartupInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${admin.email:}") String adminEmail,
            @Value("${admin.password:}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank()
                || adminPassword == null || adminPassword.isBlank()) {
            return;
        }
        if (adminPassword.length() < 8) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD must be at least 8 characters");
        }
        String email = adminEmail.trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByEmail(email).isPresent()) {
            return;
        }
        UserEntity admin = new UserEntity(
                UUID.randomUUID().toString(),
                email,
                passwordEncoder.encode(adminPassword),
                RoleConstants.ROLE_ADMIN,
                null
        );
        userRepository.save(admin);
    }
}
