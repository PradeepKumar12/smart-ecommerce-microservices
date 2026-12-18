package com.smartecommerce.inventory.api;

import com.smartecommerce.contracts.CommonErrorResponse;
import com.smartecommerce.inventory.service.ForbiddenException;
import com.smartecommerce.inventory.service.StockNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(StockNotFoundException.class)
    ResponseEntity<CommonErrorResponse> notFound(
            StockNotFoundException exception, HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, "Not Found", exception.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenException.class)
    ResponseEntity<CommonErrorResponse> forbidden(
            ForbiddenException exception, HttpServletRequest request) {
        return response(HttpStatus.FORBIDDEN, "Forbidden", exception.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<CommonErrorResponse> badRequest(
            IllegalArgumentException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "Bad Request", exception.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<CommonErrorResponse> invalidParameter(
            MethodArgumentTypeMismatchException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "Bad Request", "Invalid request parameter", request);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<CommonErrorResponse> missingHeader(
            MissingRequestHeaderException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "Bad Request",
                "Trusted gateway header is missing", request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<CommonErrorResponse> validation(
            MethodArgumentNotValidException exception, HttpServletRequest request) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return response(HttpStatus.BAD_REQUEST, "Bad Request",
                message.isBlank() ? "Validation failed" : message, request);
    }

    private ResponseEntity<CommonErrorResponse> response(
            HttpStatus status, String error, String message,
            HttpServletRequest request) {
        return ResponseEntity.status(status).body(new CommonErrorResponse(
                Instant.now(), status.value(), error, message,
                request.getRequestURI(), request.getHeader("X-Correlation-Id")));
    }
}
