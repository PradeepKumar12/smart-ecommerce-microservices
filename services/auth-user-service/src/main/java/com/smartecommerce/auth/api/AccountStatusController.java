package com.smartecommerce.auth.api;

import org.springframework.http.ResponseEntity;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "bearerAuth")
public class AccountStatusController {
    @GetMapping("/internal/auth/active")
    public ResponseEntity<Void> active() {
        return ResponseEntity.noContent().build();
    }
}
