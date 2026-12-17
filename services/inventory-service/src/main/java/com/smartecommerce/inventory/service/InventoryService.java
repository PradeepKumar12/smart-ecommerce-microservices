package com.smartecommerce.inventory.service;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.OrderItem;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.PaymentFailed;
import com.smartecommerce.contracts.events.ProductCreated;
import com.smartecommerce.contracts.events.StockReservationFailed;
import com.smartecommerce.contracts.events.StockReserved;
import com.smartecommerce.contracts.events.StockReleased;
import com.smartecommerce.inventory.api.StockResponse;
import com.smartecommerce.inventory.domain.ProcessedEventEntity;
import com.smartecommerce.inventory.domain.ProcessedEventRepository;
import com.smartecommerce.inventory.domain.ReservationEntity;
import com.smartecommerce.inventory.domain.ReservationRepository;
import com.smartecommerce.inventory.domain.StockEntity;
import com.smartecommerce.inventory.domain.StockMovementEntity;
import com.smartecommerce.inventory.domain.StockMovementRepository;
import com.smartecommerce.inventory.domain.StockRepository;
import com.smartecommerce.inventory.outbox.OutboxEntity;
import com.smartecommerce.inventory.outbox.OutboxRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InventoryService {
    private final StockRepository stockRepository;
    private final ReservationRepository reservationRepository;
    private final StockMovementRepository movementRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final OutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;
    private final int lowStockThreshold;

    public InventoryService(StockRepository stockRepository,
                            ReservationRepository reservationRepository,
                            StockMovementRepository movementRepository,
                            ProcessedEventRepository processedEventRepository,
                            OutboxRepository outboxRepository,
                            JsonMapper jsonMapper,
                            @Value("${inventory.low-stock-threshold:5}") int lowStockThreshold) {
        this.stockRepository = stockRepository;
        this.reservationRepository = reservationRepository;
        this.movementRepository = movementRepository;
        this.processedEventRepository = processedEventRepository;
        this.outboxRepository = outboxRepository;
        this.jsonMapper = jsonMapper;
        this.lowStockThreshold = lowStockThreshold;
    }

    @Transactional
    public boolean markProcessed(String eventId, String eventType) {
        if (processedEventRepository.existsById(eventId)) return false;
        processedEventRepository.save(new ProcessedEventEntity(eventId, eventType));
        return true;
    }

    @Transactional
    public void createStock(ProductCreated payload) {
        if (stockRepository.findByProductId(payload.productId()).isEmpty()) {
            stockRepository.save(new StockEntity(payload.productId(), payload.sellerId()));
        }
    }

    @Transactional
    public StockResponse setStock(String sellerId, String role, String productId, int quantity) {
        requireSellerOrAdmin(role);
        StockEntity stock = stockRepository.findByProductId(productId)
                .orElseThrow(() -> new StockNotFoundException("Stock not found"));
        if (!"ROLE_ADMIN".equals(role) && !sellerId.equals(stock.getSellerId())) {
            throw new ForbiddenException("Insufficient permissions");
        }
        int change = quantity - stock.getAvailableQuantity();
        stock.setAvailableQuantity(quantity);
        movementRepository.save(new StockMovementEntity(
                productId, "STOCK_ADJUSTMENT", change, sellerId));
        StockEntity saved = stockRepository.save(stock);
        return toResponse(saved);
    }

    public StockResponse viewOwnStock(String sellerId, String role, String productId) {
        requireSeller(role);
        StockEntity stock = stockRepository.findByProductId(productId)
                .orElseThrow(() -> new StockNotFoundException("Stock not found"));
        if (!sellerId.equals(stock.getSellerId())) throw new ForbiddenException("Insufficient permissions");
        return toResponse(stock);
    }

    public List<StockResponse> listOwnStock(String sellerId, String role) {
        requireSeller(role);
        return stockRepository.findBySellerId(sellerId).stream().map(this::toResponse).toList();
    }

    public List<StockResponse> listLowStock(String sellerId, String role) {
        requireSeller(role);
        return stockRepository.findBySellerId(sellerId).stream()
                .filter(stock -> stock.getAvailableQuantity() <= lowStockThreshold)
                .map(this::toResponse).toList();
    }

    public List<StockResponse> listAll(String role) {
        requireAdmin(role);
        return stockRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public void reserve(String eventId, UUID correlationId, String eventType, OrderPlaced payload) {
        if (!markProcessed(eventId, eventType)) return;
        if (payload.items() == null || payload.items().isEmpty()) {
            publishReservationFailure(payload.orderId(), null, 0, "OrderPlaced contains no items",
                    correlationId);
            return;
        }

        Map<String, Integer> quantities;
        try {
            quantities = aggregate(payload.items());
        } catch (IllegalArgumentException exception) {
            publishReservationFailure(
                    payload.orderId(), null, 0, exception.getMessage(), correlationId);
            return;
        }
        List<StockEntity> locked = new ArrayList<>();
        String failureProduct = null;
        int failureQuantity = 0;

        for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
            StockEntity stock = stockRepository.findByProductIdForUpdate(entry.getKey()).orElse(null);
            if (stock == null) {
                failureProduct = entry.getKey();
                failureQuantity = entry.getValue();
                break;
            }
            if (stock.getAvailableQuantity() < entry.getValue()) {
                failureProduct = entry.getKey();
                failureQuantity = entry.getValue();
                break;
            }
            locked.add(stock);
        }

        if (failureProduct != null) {
            publishReservationFailure(payload.orderId(), failureProduct, failureQuantity,
                    "Insufficient stock", correlationId);
            return;
        }

        for (StockEntity stock : locked) {
            int quantity = quantities.get(stock.getProductId());
            stock.setAvailableQuantity(stock.getAvailableQuantity() - quantity);
            stockRepository.save(stock);
            reservationRepository.save(new ReservationEntity(payload.orderId(), stock.getProductId(), quantity));
            movementRepository.save(new StockMovementEntity(
                    stock.getProductId(), "RESERVED", -quantity, payload.orderId()));
            publishStockReserved(payload.orderId(), stock.getProductId(), quantity, correlationId);
        }
    }

    @Transactional
    public void release(String eventId, String eventType, String orderId, String reason,
                        UUID correlationId) {
        if (!markProcessed(eventId, eventType)) return;
        for (ReservationEntity reservation :
                reservationRepository.findByOrderIdAndStatus(orderId, "RESERVED")) {
            stockRepository.addAvailableQuantity(
                    reservation.getProductId(), reservation.getQuantity(), Instant.now());
            reservation.release();
            reservationRepository.save(reservation);
            movementRepository.save(new StockMovementEntity(
                    reservation.getProductId(), "RELEASED",
                    reservation.getQuantity(), orderId));
            UUID eventUuid = UUID.randomUUID();
            EventEnvelope<StockReleased> event = new EventEnvelope<>(
                    eventUuid, EventTypes.STOCK_RELEASED, Instant.now(),
                    correlationId, 1,
                    new StockReleased(orderId, reservation.getProductId(),
                            reservation.getQuantity(), reason));
            outboxRepository.save(new OutboxEntity(
                    UUID.randomUUID().toString(), eventUuid.toString(),
                    EventTypes.STOCK_RELEASED, TopicConstants.INVENTORY_TOPIC,
                    jsonMapper.writeValueAsString(event)));
        }
    }

    private Map<String, Integer> aggregate(List<OrderItem> items) {
        Map<String, Integer> quantities = new LinkedHashMap<>();
        for (OrderItem item : items) {
            if (item.productId() == null || item.productId().isBlank() || item.quantity() <= 0) {
                throw new IllegalArgumentException("Invalid order item");
            }
            quantities.merge(item.productId(), item.quantity(), Integer::sum);
        }
        return quantities;
    }

    private void publishStockReserved(String orderId, String productId, int quantity,
                                      UUID correlationId) {
        UUID eventId = UUID.randomUUID();
        EventEnvelope<StockReserved> event = new EventEnvelope<>(
                eventId, EventTypes.STOCK_RESERVED, Instant.now(),
                correlationId, 1, new StockReserved(orderId, productId, quantity));
        outboxRepository.save(new OutboxEntity(
                UUID.randomUUID().toString(), eventId.toString(),
                EventTypes.STOCK_RESERVED, TopicConstants.INVENTORY_TOPIC,
                jsonMapper.writeValueAsString(event)));
    }

    private void publishReservationFailure(String orderId, String productId, int quantity,
                                           String reason, UUID correlationId) {
        UUID eventId = UUID.randomUUID();
        EventEnvelope<StockReservationFailed> event = new EventEnvelope<>(
                eventId, EventTypes.STOCK_RESERVATION_FAILED, Instant.now(),
                correlationId, 1,
                new StockReservationFailed(orderId,
                        productId == null ? "" : productId, quantity, reason));
        outboxRepository.save(new OutboxEntity(
                UUID.randomUUID().toString(), eventId.toString(),
                EventTypes.STOCK_RESERVATION_FAILED, TopicConstants.INVENTORY_TOPIC,
                jsonMapper.writeValueAsString(event)));
    }

    private void requireSeller(String role) {
        if (!"ROLE_SELLER".equals(role)) throw new ForbiddenException("Insufficient permissions");
    }

    private void requireSellerOrAdmin(String role) {
        if (!"ROLE_SELLER".equals(role) && !"ROLE_ADMIN".equals(role)) {
            throw new ForbiddenException("Insufficient permissions");
        }
    }

    private void requireAdmin(String role) {
        if (!"ROLE_ADMIN".equals(role)) throw new ForbiddenException("Insufficient permissions");
    }

    private StockResponse toResponse(StockEntity stock) {
        return new StockResponse(
                stock.getProductId(), stock.getSellerId(),
                stock.getAvailableQuantity(), stock.getVersion());
    }
}
