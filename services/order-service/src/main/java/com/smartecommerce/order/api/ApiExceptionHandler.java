package com.smartecommerce.order.api;

import com.smartecommerce.contracts.CommonErrorResponse;
import com.smartecommerce.order.product.ProductLookupException;
import com.smartecommerce.order.dashboard.InventoryLookupException;
import com.smartecommerce.order.service.OrderException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(OrderException.class)
    ResponseEntity<CommonErrorResponse> order(OrderException ex, HttpServletRequest req) {
        HttpStatus status = switch (ex.kind()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        return error(status, ex.getMessage(), req);
    }

    @ExceptionHandler(ProductLookupException.class)
    ResponseEntity<CommonErrorResponse> product(ProductLookupException ex, HttpServletRequest req) {
        HttpStatus status = switch (ex.reason()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INVALID_RESPONSE -> HttpStatus.BAD_GATEWAY;
        };
        return error(status, ex.getMessage(), req);
    }

    @ExceptionHandler(InventoryLookupException.class)
    ResponseEntity<CommonErrorResponse> inventory(InventoryLookupException ex, HttpServletRequest req) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Inventory service unavailable", req);
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            MissingRequestHeaderException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<CommonErrorResponse> badRequest(Exception ex, HttpServletRequest req) {
        return error(HttpStatus.BAD_REQUEST, "Invalid request", req);
    }

    private ResponseEntity<CommonErrorResponse> error(HttpStatus status, String message, HttpServletRequest req) {
        return ResponseEntity.status(status).body(new CommonErrorResponse(Instant.now(), status.value(),
                status.getReasonPhrase(), message, req.getRequestURI(), req.getHeader("X-Correlation-Id")));
    }
}
