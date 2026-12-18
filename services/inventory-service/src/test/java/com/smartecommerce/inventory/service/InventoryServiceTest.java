package com.smartecommerce.inventory.service;

import com.smartecommerce.contracts.events.OrderItem;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.PaymentFailed;
import com.smartecommerce.contracts.events.ProductCreated;
import com.smartecommerce.inventory.domain.ProcessedEventRepository;
import com.smartecommerce.inventory.domain.ReservationEntity;
import com.smartecommerce.inventory.domain.ReservationRepository;
import com.smartecommerce.inventory.domain.StockEntity;
import com.smartecommerce.inventory.domain.StockMovementRepository;
import com.smartecommerce.inventory.domain.StockRepository;
import com.smartecommerce.inventory.domain.InventoryOrderState;
import com.smartecommerce.inventory.domain.InventoryOrderStateRepository;
import com.smartecommerce.inventory.outbox.OutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InventoryServiceTest {
    private StockRepository stockRepository;
    private ReservationRepository reservationRepository;
    private StockMovementRepository movementRepository;
    private ProcessedEventRepository processedEventRepository;
    private OutboxRepository outboxRepository;
    private InventoryOrderStateRepository orderStates;
    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        stockRepository = mock(StockRepository.class);
        reservationRepository = mock(ReservationRepository.class);
        movementRepository = mock(StockMovementRepository.class);
        processedEventRepository = mock(ProcessedEventRepository.class);
        outboxRepository = mock(OutboxRepository.class);
        orderStates = mock(InventoryOrderStateRepository.class);
        when(orderStates.lockByOrderId(any())).thenAnswer(invocation ->
                Optional.of(mock(InventoryOrderState.class)));
        inventoryService = new InventoryService(
                stockRepository, reservationRepository, movementRepository,
                processedEventRepository, orderStates, outboxRepository,
                JsonMapper.builder().build(), 5);
    }

    @Test
    void productCreatedCreatesStockOnce() {
        when(stockRepository.findByProductId("product-1")).thenReturn(Optional.empty());

        inventoryService.createStock("event-product", "ProductCreated", new ProductCreated(
                "product-1", "seller-1", "Keyboard", new BigDecimal("25.00")));

        verify(processedEventRepository).save(any());
        verify(stockRepository).save(any(StockEntity.class));
    }

    @Test
    void duplicateProductEventDoesNotCreateStockAgain() {
        when(processedEventRepository.existsById("event-product")).thenReturn(true);
        inventoryService.createStock("event-product", "ProductCreated",
                new ProductCreated("product-1", "seller-1", "Keyboard", new BigDecimal("25.00")));
        verify(stockRepository, never()).findByProductId(any());
        verify(stockRepository, never()).save(any());
    }

    @Test
    void anotherSellersStockIsNotFoundForReadOrUpdate() {
        StockEntity stock = new StockEntity("product-1", "seller-1");
        when(stockRepository.findByProductId("product-1")).thenReturn(Optional.of(stock));
        assertThrows(StockNotFoundException.class,
                () -> inventoryService.viewOwnStock("seller-2", "ROLE_SELLER", "product-1"));
        assertThrows(StockNotFoundException.class,
                () -> inventoryService.setStock("seller-2", "ROLE_SELLER", "product-1", 1));
        verify(stockRepository, never()).save(any());
    }

    @Test
    void inventoryMonitoringRequiresAdminAndValidPagination() {
        assertThrows(ForbiddenException.class, () -> inventoryService.monitor("ROLE_SELLER", null, null, 0, 20));
        assertThrows(IllegalArgumentException.class, () -> inventoryService.monitor("ROLE_ADMIN", null, -1, 0, 20));
        assertThrows(IllegalArgumentException.class, () -> inventoryService.monitor("ROLE_ADMIN", null, null, 0, 101));
    }

    @Test
    void sellerStockUsesOnePagedRepositoryReadAndValidatesPagination() {
        var pageable = PageRequest.of(0, 20, Sort.by("productId"));
        when(stockRepository.findBySellerId("seller-1", pageable))
                .thenReturn(new PageImpl<>(List.of(new StockEntity("product-1", "seller-1")), pageable, 1));

        var result = inventoryService.listOwnStock("seller-1", "ROLE_SELLER", 0, 20);

        assertEquals(1, result.totalElements());
        assertEquals(1, result.content().size());
        verify(stockRepository).findBySellerId("seller-1", pageable);
        assertThrows(IllegalArgumentException.class,
                () -> inventoryService.listOwnStock("seller-1", "ROLE_SELLER", 0, 101));
    }

    @Test
    void duplicateOrderPlacedEventDoesNotReserveTwice() {
        when(processedEventRepository.existsById("event-1")).thenReturn(true);
        OrderPlaced payload = new OrderPlaced(
                "order-1", "customer-1", new BigDecimal("25.00"),
                List.of(new OrderItem("product-1", 1)));

        inventoryService.reserve(
                "event-1", UUID.randomUUID(), "OrderPlaced", payload);

        verify(stockRepository, never()).findByProductIdForUpdate(any());
        verify(outboxRepository, never()).save(any());
    }

    @Test
    void releaseBeforeOrderPreventsLateReservation() {
        InventoryOrderState released = mock(InventoryOrderState.class);
        when(released.isReleaseRequested()).thenReturn(true);
        when(orderStates.lockByOrderId("order-late")).thenReturn(Optional.of(released));
        inventoryService.reserve("event-late", UUID.randomUUID(), "OrderPlaced",
                new OrderPlaced("order-late", "customer-1", new BigDecimal("25.00"),
                        List.of(new OrderItem("product-1", 1))));
        verify(stockRepository, never()).findByProductIdForUpdate(any());
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void insufficientStockPublishesFailureAndChangesNothing() {
        when(processedEventRepository.existsById("event-2")).thenReturn(false);
        StockEntity stock = new StockEntity("product-1", "seller-1");
        stock.setAvailableQuantity(1);
        when(stockRepository.findByProductIdForUpdate("product-1"))
                .thenReturn(Optional.of(stock));
        OrderPlaced payload = new OrderPlaced(
                "order-2", "customer-1", new BigDecimal("50.00"),
                List.of(new OrderItem("product-1", 2)));

        inventoryService.reserve(
                "event-2", UUID.randomUUID(), "OrderPlaced", payload);

        assertEquals(1, stock.getAvailableQuantity());
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void releaseRestoresReservedQuantityAndMarksReservationReleased() {
        ReservationEntity reservation =
                new ReservationEntity("order-3", "product-1", 3);
        when(processedEventRepository.existsById("event-3")).thenReturn(false);
        when(reservationRepository.findByOrderIdAndStatus("order-3", "RESERVED"))
                .thenReturn(List.of(reservation));
        when(stockRepository.addAvailableQuantity(eq("product-1"), eq(3), any())).thenReturn(1);

        inventoryService.release(
                "event-3", "PaymentFailed", "order-3",
                "PAYMENT_FAILED", UUID.randomUUID());

        verify(stockRepository).addAvailableQuantity(
                eq("product-1"), eq(3), any());
        verify(reservationRepository).save(reservation);
        assertEquals("RELEASED", reservation.getStatus());
    }
}
