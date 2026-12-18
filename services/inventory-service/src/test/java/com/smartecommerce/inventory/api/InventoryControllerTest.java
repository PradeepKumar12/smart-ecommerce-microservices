package com.smartecommerce.inventory.api;

import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.inventory.service.InventoryService;
import com.smartecommerce.inventory.service.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InventoryControllerTest {
    private MockMvc mockMvc;
    private InventoryService inventoryService;
    private JsonMapper jsonMapper;

    @BeforeEach
    void setUp() {
        inventoryService = mock(InventoryService.class);
        jsonMapper = JsonMapper.builder().build();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new InventoryController(inventoryService))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void sellerCanSetOwnStock() throws Exception {
        when(inventoryService.setStock("seller-1", RoleConstants.ROLE_SELLER,
                "product-1", 10))
                .thenReturn(new StockResponse("product-1", "seller-1", 10, 0));

        mockMvc.perform(put("/api/seller/stock/product-1")
                        .header("X-User-Id", "seller-1")
                        .header("X-User-Role", RoleConstants.ROLE_SELLER)
                        .contentType("application/json")
                        .content(jsonMapper.writeValueAsString(
                                new StockRequest(10))))
                .andExpect(status().isOk());

        verify(inventoryService).setStock(
                "seller-1", RoleConstants.ROLE_SELLER, "product-1", 10);
    }

    @Test
    void customerCannotViewSellerStock() throws Exception {
        org.mockito.Mockito.when(inventoryService.viewOwnStock(
                        "customer-1", RoleConstants.ROLE_CUSTOMER, "product-1"))
                .thenThrow(new ForbiddenException("Insufficient permissions"));
        mockMvc.perform(get("/api/seller/stock/product-1")
                        .header("X-User-Id", "customer-1")
                        .header("X-User-Role", RoleConstants.ROLE_CUSTOMER))
                .andExpect(status().isForbidden());
    }

    @Test
    void negativeStockIsRejected() throws Exception {
        mockMvc.perform(put("/api/seller/stock/product-1")
                        .header("X-User-Id", "seller-1")
                        .header("X-User-Role", RoleConstants.ROLE_SELLER)
                        .contentType("application/json")
                        .content("{\"availableQuantity\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sellerStockListAcceptsPageParameters() throws Exception {
        mockMvc.perform(get("/api/seller/stock?page=2&size=25")
                        .header("X-User-Id", "seller-1")
                        .header("X-User-Role", RoleConstants.ROLE_SELLER))
                .andExpect(status().isOk());

        verify(inventoryService).listOwnStock("seller-1", RoleConstants.ROLE_SELLER, 2, 25);
    }
}
