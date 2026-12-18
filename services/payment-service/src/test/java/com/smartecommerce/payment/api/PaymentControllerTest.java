package com.smartecommerce.payment.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartecommerce.payment.model.PaymentModels.PaymentResponse;
import com.smartecommerce.payment.model.PaymentModels.Status;
import com.smartecommerce.payment.service.PaymentException;
import com.smartecommerce.payment.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PaymentControllerTest {
    private PaymentService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(PaymentService.class);
        mvc = MockMvcBuilders.standaloneSetup(new PaymentController(service))
                .setControllerAdvice(new PaymentExceptionHandler()).build();
    }

    @Test
    void customerInitiatesPaymentWithoutSupplyingAnAmount() throws Exception {
        PaymentResponse response = new PaymentResponse("payment-1", "order-1",
                new BigDecimal("12.50"), Status.SUCCESS, "key-1", null,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z"));
        when(service.initiate(eq("customer-1"), eq("ROLE_CUSTOMER"), eq("order-1"),
                eq("key-1"), any())).thenReturn(response);

        mvc.perform(post("/api/payments/orders/order-1")
                        .header("X-User-Id", "customer-1")
                        .header("X-User-Role", "ROLE_CUSTOMER")
                        .header("Idempotency-Key", "key-1")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(12.5))
                .andExpect(jsonPath("$.status").value("SUCCESS"));
        verify(service).initiate(eq("customer-1"), eq("ROLE_CUSTOMER"), eq("order-1"),
                eq("key-1"), any());
    }

    @Test
    void requiresIdempotencyKeyAndEnforcesOwnershipAndRefundValidation() throws Exception {
        mvc.perform(post("/api/payments/orders/order-1")
                        .header("X-User-Id", "customer-1")
                        .header("X-User-Role", "ROLE_CUSTOMER"))
                .andExpect(status().isBadRequest());

        when(service.getForCustomer("other", "ROLE_CUSTOMER", "order-1")).thenThrow(
                new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment not found"));
        mvc.perform(get("/api/payments/orders/order-1")
                        .header("X-User-Id", "other").header("X-User-Role", "ROLE_CUSTOMER"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mvc.perform(post("/api/admin/payments/payment-1/refund")
                        .header("X-User-Id", "admin-1")
                        .header("X-User-Role", "ROLE_ADMIN")
                        .header("Idempotency-Key", "refund-1")
                        .contentType("application/json").content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());

        when(service.refund(eq("ROLE_CUSTOMER"), eq("payment-1"), eq("requested"),
                eq("refund-1"), any())).thenThrow(
                new PaymentException(PaymentException.Kind.FORBIDDEN, "Insufficient permissions"));
        mvc.perform(post("/api/admin/payments/payment-1/refund")
                        .header("X-User-Id", "customer-1")
                        .header("X-User-Role", "ROLE_CUSTOMER")
                        .header("Idempotency-Key", "refund-1")
                        .contentType("application/json").content("{\"reason\":\"requested\"}"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/admin/payments/payment-1/refund")
                        .header("X-User-Id", "admin-1")
                        .header("X-User-Role", "ROLE_ADMIN")
                        .header("Idempotency-Key", "refund-1")
                        .contentType("application/json").content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    void invalidCorrelationAndRetryRoleReturnConsistentErrors() throws Exception {
        when(service.retry(eq("customer-1"), eq("ROLE_SELLER"), eq("order-1"),
                eq("key"), any())).thenThrow(
                new PaymentException(PaymentException.Kind.FORBIDDEN, "Insufficient permissions"));
        mvc.perform(post("/api/payments/orders/order-1/retry")
                        .header("X-User-Id", "customer-1").header("X-User-Role", "ROLE_SELLER")
                        .header("Idempotency-Key", "key").header("X-Correlation-Id", "not-a-uuid"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/payments/orders/order-1/retry")
                        .header("X-User-Id", "customer-1").header("X-User-Role", "ROLE_SELLER")
                        .header("Idempotency-Key", "key"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void adminPaymentMonitoringForwardsFilters() throws Exception {
        mvc.perform(get("/api/admin/payments").header("X-User-Role", "ROLE_ADMIN")
                        .param("status", "SUCCESS").param("orderId", "order-1"))
                .andExpect(status().isOk());
        verify(service).monitor("ROLE_ADMIN", Status.SUCCESS, "order-1", 0, 20);
    }
}
