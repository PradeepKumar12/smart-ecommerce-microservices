package com.smartecommerce.auth.api;

import com.smartecommerce.auth.user.DuplicateEmailException;
import com.smartecommerce.auth.user.AccountConflictException;
import com.smartecommerce.auth.user.ResourceNotFoundException;
import com.smartecommerce.contracts.CommonErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(BadCredentialsException.class)
    ResponseEntity<CommonErrorResponse> handleBadCredentials(
            BadCredentialsException exception,
            HttpServletRequest request) {
        return response(HttpStatus.UNAUTHORIZED, "Unauthorized",
                "Invalid email or password", request);
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ResponseEntity<CommonErrorResponse> handleDuplicate(
            DuplicateEmailException exception,
            HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, "Conflict",
                exception.getMessage(), request);
    }

    @ExceptionHandler(AccountConflictException.class)
    ResponseEntity<CommonErrorResponse> handleConflict(AccountConflictException exception,
                                                        HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, "Conflict", exception.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<CommonErrorResponse> handleBadRequest(IllegalArgumentException exception,
                                                          HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "Bad Request", exception.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<CommonErrorResponse> handleInvalidParameter(MethodArgumentTypeMismatchException exception,
                                                                HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "Bad Request", "Invalid request parameter", request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<CommonErrorResponse> handleNotFound(
            ResourceNotFoundException exception,
            HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, "Not Found",
                exception.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<CommonErrorResponse> handleValidation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        if (message.isBlank()) {
            message = "Validation failed";
        }
        return response(HttpStatus.BAD_REQUEST, "Bad Request",
                message, request);
    }

    private ResponseEntity<CommonErrorResponse> response(
            HttpStatus status,
            String error,
            String message,
            HttpServletRequest request) {
        String correlationId = request.getHeader("X-Correlation-Id");
        CommonErrorResponse body = new CommonErrorResponse(
                Instant.now(),
                status.value(),
                error,
                message,
                request.getRequestURI(),
                correlationId
        );
        return ResponseEntity.status(status).body(body);
    }
}
