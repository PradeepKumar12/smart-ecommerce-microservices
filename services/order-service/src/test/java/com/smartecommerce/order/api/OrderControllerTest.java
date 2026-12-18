package com.smartecommerce.order.api;

import com.smartecommerce.order.service.OrderException;
import com.smartecommerce.order.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrderControllerTest {
    private OrderService service;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = mock(OrderService.class);
        mvc = MockMvcBuilders.standaloneSetup(new OrderController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void customerAddsCartItem() throws Exception {
        mvc.perform(post("/api/cart/items").header("X-User-Id", "customer")
                        .header("X-User-Role", "ROLE_CUSTOMER").contentType("application/json")
                        .content("{\"productId\":\"11111111-1111-1111-1111-111111111111\",\"quantity\":2}"))
                .andExpect(status().isCreated());
        verify(service).add("customer", "11111111-1111-1111-1111-111111111111", 2);
    }

    @Test
    void validationAndRolesAreEnforced() throws Exception {
        mvc.perform(post("/api/cart/items").header("X-User-Id", "customer")
                        .header("X-User-Role", "ROLE_CUSTOMER").contentType("application/json")
                        .content("{\"productId\":\"x\",\"quantity\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/seller/sales").header("X-User-Id", "customer")
                        .header("X-User-Role", "ROLE_CUSTOMER"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/cart").header("X-User-Role", "ROLE_CUSTOMER"))
                .andExpect(status().isBadRequest());
        verify(service, never()).sales(anyString());
    }

    @Test
    void otherUsersOrderIsNotFoundAndConflictIs409() throws Exception {
        when(service.details("other", "order")).thenThrow(
                new OrderException(OrderException.Kind.NOT_FOUND, "Order not found"));
        mvc.perform(get("/api/orders/order").header("X-User-Id", "other")
                        .header("X-User-Role", "ROLE_CUSTOMER"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
        when(service.cancel(eq("customer"), eq("order"), any())).thenThrow(
                new OrderException(OrderException.Kind.CONFLICT, "Invalid status transition"));
        mvc.perform(post("/api/orders/order/cancel").header("X-User-Id", "customer")
                        .header("X-User-Role", "ROLE_CUSTOMER"))
                .andExpect(status().isConflict());
    }
}
