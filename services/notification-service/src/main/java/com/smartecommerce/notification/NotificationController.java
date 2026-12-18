package com.smartecommerce.notification;

import com.smartecommerce.contracts.CommonErrorResponse;
import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.notification.NotificationRepository.Page;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestController
@RequestMapping("/api/admin/notifications")
@SecurityRequirement(name = "bearerAuth")
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public Page list(@RequestHeader("X-User-Role") String role,
                     @RequestParam(defaultValue = "0") int page,
                     @RequestParam(defaultValue = "20") int size,
                     @RequestParam(required = false) String type,
                     @RequestParam(required = false) String recipient) {
        if (!RoleConstants.ROLE_ADMIN.equals(role)) throw new ForbiddenException();
        return type == null && recipient == null ? service.list(page, size)
                : service.list(page, size, type, recipient);
    }

    static class ForbiddenException extends RuntimeException {}
}

@RestControllerAdvice
class NotificationErrorHandler {
    @ExceptionHandler(NotificationController.ForbiddenException.class)
    ResponseEntity<CommonErrorResponse> forbidden(HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "Insufficient permissions", request);
    }

    @ExceptionHandler({IllegalArgumentException.class, MissingRequestHeaderException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<CommonErrorResponse> badRequest(HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Invalid request", request);
    }

    private ResponseEntity<CommonErrorResponse> error(HttpStatus status, String message, HttpServletRequest request) {
        return ResponseEntity.status(status).body(new CommonErrorResponse(Instant.now(), status.value(),
                status.getReasonPhrase(), message, request.getRequestURI(), request.getHeader("X-Correlation-Id")));
    }
}
