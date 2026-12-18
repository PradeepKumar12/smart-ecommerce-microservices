package com.smartecommerce.notification;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class NotificationControllerTest {
    @Test
    void onlyAdminCanListNotifications() throws Exception {
        NotificationService service = mock(NotificationService.class);
        when(service.list(0, 20)).thenReturn(new NotificationRepository.Page(List.of(), 0, 20, 0, 0));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NotificationController(service))
                .setControllerAdvice(new NotificationErrorHandler()).build();
        mvc.perform(get("/api/admin/notifications").header("X-User-Role", "ROLE_ADMIN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/admin/notifications").header("X-User-Role", "ROLE_CUSTOMER"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/notifications"))
                .andExpect(status().isBadRequest());
        verify(service, times(1)).list(0, 20);
        mvc.perform(get("/api/admin/notifications").param("type", "OrderPlaced")
                        .param("recipient", "customer").header("X-User-Role", "ROLE_ADMIN"))
                .andExpect(status().isOk());
        verify(service).list(0, 20, "OrderPlaced", "customer");
    }
}
