package com.smartecommerce.product.api;

import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.product.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.mockito.ArgumentCaptor;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductControllerTest {

    private MockMvc mockMvc;
    private ProductService productService;
    private JsonMapper jsonMapper;

    @BeforeEach
    void setUp() {
        productService = mock(ProductService.class);
        jsonMapper = JsonMapper.builder().build();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ProductController(productService))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void sellerCreateUsesSellerRoleAndHeader() throws Exception {
        when(productService.create(eq("seller-100"), any(ProductRequest.class)))
                .thenReturn(new ProductResponse(
                        "product-100", "seller-100", "Keyboard",
                        null, new BigDecimal("49.99"), null, null, null));

        mockMvc.perform(post("/api/products")
                        .header("X-User-Id", "seller-100")
                        .header("X-User-Role", RoleConstants.ROLE_SELLER)
                        .contentType("application/json")
                        .content(jsonMapper.writeValueAsString(
                                new ProductRequest("Keyboard", null,
                                        new BigDecimal("49.99")))))
                .andExpect(status().isCreated());

        verify(productService).create(eq("seller-100"), any(ProductRequest.class));
    }

    @Test
    void customerCannotCreateProduct() throws Exception {
        mockMvc.perform(post("/api/products")
                        .header("X-User-Id", "customer-100")
                        .header("X-User-Role", RoleConstants.ROLE_CUSTOMER)
                        .contentType("application/json")
                        .content(jsonMapper.writeValueAsString(
                                new ProductRequest("Keyboard", null,
                                        new BigDecimal("49.99")))))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingTrustedSellerIdentityIsForbidden() throws Exception {
        mockMvc.perform(post("/api/products")
                        .header("X-User-Role", RoleConstants.ROLE_SELLER)
                        .contentType("application/json")
                        .content(jsonMapper.writeValueAsString(
                                new ProductRequest("Keyboard", null,
                                        new BigDecimal("49.99")))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ignoresClientSuppliedSellerIdAndUsesTrustedHeader() throws Exception {
        when(productService.create(eq("seller-100"), any(ProductRequest.class)))
                .thenReturn(new ProductResponse("product-100", "seller-100", "Keyboard",
                        null, new BigDecimal("49.99"), null, null, null));

        mockMvc.perform(post("/api/products")
                        .header("X-User-Id", "seller-100")
                        .header("X-User-Role", RoleConstants.ROLE_SELLER)
                        .contentType("application/json")
                        .content("{\"name\":\"Keyboard\",\"description\":null,"
                                + "\"price\":49.99,\"sellerId\":\"seller-victim\"}"))
                .andExpect(status().isCreated());

        ArgumentCaptor<ProductRequest> request = ArgumentCaptor.forClass(ProductRequest.class);
        verify(productService).create(eq("seller-100"), request.capture());
        assertEquals("Keyboard", request.getValue().name());
    }
}
