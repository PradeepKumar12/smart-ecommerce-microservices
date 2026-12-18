package com.smartecommerce.order.service;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.events.PaymentRefunded;
import com.smartecommerce.contracts.events.PaymentSucceeded;
import com.smartecommerce.contracts.events.StockReservationFailed;
import com.smartecommerce.contracts.events.StockReleaseCompleted;
import com.smartecommerce.order.model.OrderModels.CartItem;
import com.smartecommerce.order.model.OrderModels.Item;
import com.smartecommerce.order.model.OrderModels.Order;
import com.smartecommerce.order.model.OrderModels.Sale;
import com.smartecommerce.order.model.OrderModels.Status;
import com.smartecommerce.order.product.ProductCatalogClient;
import com.smartecommerce.order.product.ProductLookupException;
import com.smartecommerce.order.product.ProductQuote;
import com.smartecommerce.order.repository.OrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderServiceTest {
    private static final String PRODUCT = "11111111-1111-1111-1111-111111111111";
    private OrderRepository repo;
    private ProductCatalogClient catalog;
    private OrderService service;

    @BeforeEach
    void setup() {
        repo = mock(OrderRepository.class);
        catalog = mock(ProductCatalogClient.class);
        service = new OrderService(repo, catalog, JsonMapper.builder().build());
    }

    @Test
    void checkoutSnapshotsPriceAndWritesOutboxBeforeClearingCart() {
        when(repo.cart("customer")).thenReturn(List.of(new CartItem(PRODUCT, 2)));
        when(catalog.getActiveProduct(eq(PRODUCT), any())).thenReturn(new ProductQuote(
                PRODUCT, "seller", "Keyboard", new BigDecimal("19.99")));
        Order order = service.checkout("customer", null);
        assertEquals(Status.PENDING, order.status());
        assertEquals(new BigDecimal("39.98"), order.totalAmount());
        assertEquals("seller", order.items().getFirst().sellerId());
        assertEquals(new BigDecimal("19.99"), order.items().getFirst().unitPrice());
        var sequence = inOrder(repo);
        sequence.verify(repo).lockCart("customer");
        sequence.verify(repo).insertOrder(order);
        sequence.verify(repo).outbox(anyString(), eq(order.id()), eq(EventTypes.ORDER_PLACED),
                eq("ecommerce.orders"), contains("\"quantity\":2"));
        sequence.verify(repo).clearCart("customer");
    }

    @Test
    void checkoutStopsWhenProductUnavailableOrCartEmpty() {
        when(repo.cart("customer")).thenReturn(List.of(new CartItem(PRODUCT, 1)));
        when(catalog.getActiveProduct(eq(PRODUCT), any())).thenThrow(new ProductLookupException(
                ProductLookupException.Reason.UNAVAILABLE, "unavailable"));
        assertThrows(ProductLookupException.class, () -> service.checkout("customer", null));
        verify(repo, never()).insertOrder(any());
        verify(repo, never()).clearCart(anyString());
        when(repo.cart("customer")).thenReturn(List.of());
        assertEquals(OrderException.Kind.CONFLICT,
                assertThrows(OrderException.class, () -> service.checkout("customer", null)).kind());
    }

    @Test
    void cartValidationAndOwnershipAreEnforced() {
        assertThrows(IllegalArgumentException.class, () -> service.add("customer", PRODUCT, 0));
        assertThrows(IllegalArgumentException.class, () -> service.add("customer", "../x", 1));
        assertThrows(OrderException.class, () -> service.cart(""));
        when(repo.find("order", false)).thenReturn(Optional.of(order(Status.PENDING, false)));
        assertEquals(OrderException.Kind.NOT_FOUND,
                assertThrows(OrderException.class, () -> service.details("other", "order")).kind());
        when(repo.hasCartItem("customer", PRODUCT)).thenReturn(true);
        assertEquals(OrderException.Kind.CONFLICT,
                assertThrows(OrderException.class, () -> service.add("customer", PRODUCT, 1)).kind());
    }

    @Test
    void cancellationAndStatusTransitionRulesAreEnforced() {
        when(repo.find("order", true)).thenReturn(Optional.of(order(Status.PENDING, false)));
        when(repo.find("order", false)).thenReturn(Optional.of(order(Status.CANCELLED, false)));
        assertEquals(Status.CANCELLED, service.cancel("customer", "order", null).status());
        verify(repo).status("order", Status.CANCELLED);
        verify(repo).outbox(anyString(), eq("order"), eq(EventTypes.ORDER_CANCELLED), anyString(), anyString());
        when(repo.find("order", true)).thenReturn(Optional.of(order(Status.SHIPPED, true)));
        assertEquals(OrderException.Kind.CONFLICT,
                assertThrows(OrderException.class, () -> service.cancel("customer", "order", null)).kind());
        service.advance("order", Status.DELIVERED, null);
        verify(repo).status("order", Status.DELIVERED);
        verify(repo).outbox(anyString(), eq("order"), eq(EventTypes.ORDER_STATUS_CHANGED),
                eq("ecommerce.orders"), contains("\"status\":\"DELIVERED\""));
        assertThrows(OrderException.class, () -> service.advance("order", Status.CONFIRMED, null));
    }

    @Test
    void adminCannotConfirmPendingOrder() {
        when(repo.find("order", true)).thenReturn(Optional.of(order(Status.PENDING, false)));
        assertEquals(OrderException.Kind.CONFLICT,
                assertThrows(OrderException.class, () -> service.advance("order", Status.CONFIRMED, null)).kind());
        verify(repo, never()).status(anyString(), any());
    }

    @Test
    void sellerOrdersUseTheCallerIdentityAndValidatePagination() {
        when(repo.sellerOrderCount("seller")).thenReturn(1L);
        var result = service.sellerOrders("seller", 0, 20);
        assertEquals(1, result.totalElements());
        verify(repo).sellerOrders("seller", 0, 20);
        assertThrows(IllegalArgumentException.class, () -> service.sellerOrders("seller", 0, 101));
    }

    @Test
    void paymentEventsAreIdempotentAndRefundsUseSnapshotSellerSubtotals() {
        Order paid = order(Status.CONFIRMED, true);
        when(repo.find("order", true)).thenReturn(Optional.of(paid));
        when(repo.markEvent(anyString(), anyString())).thenReturn(true, false);
        when(repo.priorRefunds("order")).thenReturn(Map.of());
        var event = new EventEnvelope<>(UUID.randomUUID(), EventTypes.PAYMENT_REFUNDED, Instant.now(),
                UUID.randomUUID(), 1, new PaymentRefunded("payment", "order", new BigDecimal("0.01"), "test"));
        service.paymentRefunded(event);
        service.paymentRefunded(event);
        verify(repo, times(1)).addRefund("order", new BigDecimal("0.01"));
        verify(repo).insertRefund(event.eventId().toString(), "order", "seller", new BigDecimal("0.01"));
    }

    @Test
    void successfulPaymentMustMatchAndConfirmsPendingOrder() {
        when(repo.find("order", true)).thenReturn(Optional.of(order(Status.PENDING, false)));
        when(repo.markEvent(anyString(), anyString())).thenReturn(true);
        var event = new EventEnvelope<>(UUID.randomUUID(), EventTypes.PAYMENT_SUCCEEDED, Instant.now(),
                UUID.randomUUID(), 1, new PaymentSucceeded("payment", "order", new BigDecimal("10.00")));
        service.paymentSucceeded(event);
        verify(repo).markPaid("order", "payment");
        verify(repo).status("order", Status.CONFIRMED);
        var bad = new EventEnvelope<>(UUID.randomUUID(), EventTypes.PAYMENT_SUCCEEDED, Instant.now(),
                UUID.randomUUID(), 1, new PaymentSucceeded("payment", "order", new BigDecimal("9.00")));
        assertThrows(IllegalArgumentException.class, () -> service.paymentSucceeded(bad));
    }

    @Test
    void reservationFailureCancelsPendingOrderOnce() {
        when(repo.find("order", true)).thenReturn(Optional.of(order(Status.PENDING, false)));
        when(repo.markEvent(anyString(), anyString())).thenReturn(true, false);
        var event = new EventEnvelope<>(UUID.randomUUID(), EventTypes.STOCK_RESERVATION_FAILED,
                Instant.now(), UUID.randomUUID(), 1,
                new StockReservationFailed("order", PRODUCT, 1, "Insufficient stock"));
        service.stockReservationFailed(event);
        service.stockReservationFailed(event);
        verify(repo, times(1)).status("order", Status.CANCELLED);
        verify(repo, times(1)).outbox(anyString(), eq("order"), eq(EventTypes.ORDER_CANCELLED),
                eq("ecommerce.orders"), contains("STOCK_RESERVATION_FAILED"));
    }

    @Test
    void reservationFailureDoesNotCancelConfirmedOrder() {
        when(repo.find("order", true)).thenReturn(Optional.of(order(Status.CONFIRMED, true)));
        when(repo.markEvent(anyString(), anyString())).thenReturn(true);
        var event = new EventEnvelope<>(UUID.randomUUID(), EventTypes.STOCK_RESERVATION_FAILED,
                Instant.now(), UUID.randomUUID(), 1,
                new StockReservationFailed("order", PRODUCT, 1, "Insufficient stock"));
        assertThrows(IllegalStateException.class, () -> service.stockReservationFailed(event));
        verify(repo, never()).status(anyString(), any());
    }

    @Test
    void paymentFailureCancelsAfterStockReleaseAndIsIdempotent() {
        when(repo.find("order", true)).thenReturn(Optional.of(order(Status.PENDING, false)));
        when(repo.markEvent(anyString(), anyString())).thenReturn(true, false);
        var event = new EventEnvelope<>(UUID.randomUUID(), EventTypes.STOCK_RELEASE_COMPLETED,
                Instant.now(), UUID.randomUUID(), 1, new StockReleaseCompleted("order", "PAYMENT_FAILED"));
        service.stockReleaseCompleted(event);
        service.stockReleaseCompleted(event);
        verify(repo, times(1)).status("order", Status.CANCELLED);
        verify(repo, times(1)).outbox(anyString(), eq("order"), eq(EventTypes.ORDER_CANCELLED),
                eq("ecommerce.orders"), contains("PAYMENT_FAILED"));
    }

    @Test
    void expiredPendingOrdersAreCancelledWithOriginalCorrelation() {
        UUID correlation = UUID.randomUUID();
        when(repo.lockExpiredPending(any(), eq(50))).thenReturn(
                List.of(new OrderRepository.ExpiredOrder("order", correlation.toString())));
        service.cancelExpired(Duration.ofMinutes(15));
        verify(repo).status("order", Status.CANCELLED);
        verify(repo).outbox(anyString(), eq("order"), eq(EventTypes.ORDER_CANCELLED),
                eq("ecommerce.orders"), contains(correlation.toString()));
        assertThrows(IllegalArgumentException.class, () -> service.cancelExpired(Duration.ZERO));
    }

    @Test
    void salesAggregateRefundsAndUtcPeriods() {
        when(repo.sales("seller")).thenReturn(List.of(
                new Sale("order", Instant.parse("2026-01-02T00:00:00Z"), 2,
                        new BigDecimal("10.00"), new BigDecimal("2.50"))));
        var sales = service.sales("seller");
        assertEquals(new BigDecimal("7.50"), sales.netRevenue());
        assertEquals(2, sales.soldQuantity());
        assertEquals("2026-01-02", sales.daily().getFirst().period());
        assertEquals("2026-01", sales.monthly().getFirst().period());
    }

    @Test
    void platformSalesIncludeRefundsAndCountOrdersOnce() {
        when(repo.platformSales()).thenReturn(List.of(
                new Sale("order", Instant.parse("2026-01-02T00:00:00Z"), 3,
                        new BigDecimal("15.00"), new BigDecimal("2.50"))));
        var sales = service.platformSales();
        assertEquals(1, sales.totalOrders());
        assertEquals(3, sales.soldQuantity());
        assertEquals(new BigDecimal("15.00"), sales.gross());
        assertEquals(new BigDecimal("12.50"), sales.netRevenue());
    }

    private static Order order(Status status, boolean paid) {
        return new Order("order", "customer", status, new BigDecimal("10.00"), paid,
                paid ? "payment" : null, new BigDecimal("0.00"), Instant.parse("2026-01-02T00:00:00Z"),
                List.of(new Item(PRODUCT, "Keyboard", "seller", new BigDecimal("10.00"), 1, new BigDecimal("10.00"))));
    }
}
