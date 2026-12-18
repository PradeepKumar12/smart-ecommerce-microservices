package com.smartecommerce.order.event;

import com.smartecommerce.order.service.OrderService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.argThat;

class PaymentListenerTest {
    @Test
    void parsesRefundAmountWithoutFloatingPointLoss() {
        OrderService service = mock(OrderService.class);
        var listener = new PaymentListener(service, JsonMapper.builder().build());
        listener.receive("""
                {"eventId":"11111111-1111-1111-1111-111111111111","eventType":"PaymentRefunded",
                 "occurredAt":"2026-01-01T00:00:00Z","correlationId":"22222222-2222-2222-2222-222222222222",
                 "version":1,"payload":{"paymentId":"p","orderId":"o","amount":12345678901234567.89,"reason":"test"}}
                """);
        verify(service).paymentRefunded(argThat(event ->
                new BigDecimal("12345678901234567.89").equals(event.payload().amount())));
    }
}
