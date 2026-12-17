package com.smartecommerce.product.api;

import com.smartecommerce.contracts.CommonErrorResponse;
import com.smartecommerce.product.service.ForbiddenException;
import com.smartecommerce.product.service.ProductNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ProductNotFoundException.class)
    ResponseEntity<CommonErrorResponse> notFound(
            ProductNotFoundException exception,
            HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, "Not Found",
                exception.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenException.class)
    ResponseEntity<CommonErrorResponse> forbidden(
            ForbiddenException exception,
            HttpServletRequest request) {
        return response(HttpStatus.FORBIDDEN, "Forbidden",
                exception.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<CommonErrorResponse> badRequest(
            IllegalArgumentException exception,
            HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "Bad Request",
                exception.getMessage(), request);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<CommonErrorResponse> missingHeader(
            MissingRequestHeaderException exception,
            HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "Bad Request",
                "Trusted gateway header is missing", request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<CommonErrorResponse> validation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return response(HttpStatus.BAD_REQUEST, "Bad Request",
                message.isBlank() ? "Validation failed" : message, request);
    }

    private ResponseEntity<CommonErrorResponse> response(
            HttpStatus status, String error, String message,
            HttpServletRequest request) {
        CommonErrorResponse body = new CommonErrorResponse(
                Instant.now(),
                status.value(),
                error,
                message,
                request.getRequestURI(),
                request.getHeader("X-Correlation-Id")
        );
        return ResponseEntity.status(status).body(body);
    }
}
