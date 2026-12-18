package com.smartecommerce.order.dashboard;

import com.smartecommerce.order.api.ApiExceptionHandler;
import com.smartecommerce.order.service.OrderService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SellerDashboardControllerTest {
    @Test
    void dashboardRequiresSellerAndUsesCallerIdentity() throws Exception {
        OrderService orders = mock(OrderService.class);
        InventoryDashboardClient inventory = mock(InventoryDashboardClient.class);
        var emptyPage = new InventoryDashboardClient.StockPage(List.of(), 0, 100, 0, 0);
        when(inventory.stock("seller", "Bearer token", false)).thenReturn(emptyPage);
        when(inventory.stock("seller", "Bearer token", true)).thenReturn(emptyPage);
        var mvc = MockMvcBuilders.standaloneSetup(new SellerDashboardController(orders, inventory))
                .setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(get("/api/seller/dashboard").header("X-User-Id", "seller")
                        .header("X-User-Role", "ROLE_CUSTOMER").header("Authorization", "Bearer token"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/seller/dashboard").header("X-User-Id", "seller")
                        .header("X-User-Role", "ROLE_SELLER").header("Authorization", "Bearer token"))
                .andExpect(status().isOk());
        verify(orders).sales("seller");
        verify(inventory).stock("seller", "Bearer token", true);
    }
}
