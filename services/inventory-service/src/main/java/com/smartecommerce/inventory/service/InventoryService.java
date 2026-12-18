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
import com.smartecommerce.contracts.events.StockReleaseCompleted;
import com.smartecommerce.inventory.api.StockResponse;
import com.smartecommerce.inventory.domain.ProcessedEventEntity;
import com.smartecommerce.inventory.domain.ProcessedEventRepository;
import com.smartecommerce.inventory.domain.ReservationEntity;
import com.smartecommerce.inventory.domain.ReservationRepository;
import com.smartecommerce.inventory.domain.StockEntity;
import com.smartecommerce.inventory.domain.StockMovementEntity;
import com.smartecommerce.inventory.domain.StockMovementRepository;
import com.smartecommerce.inventory.domain.StockRepository;
import com.smartecommerce.inventory.domain.InventoryOrderState;
import com.smartecommerce.inventory.domain.InventoryOrderStateRepository;
import com.smartecommerce.inventory.outbox.OutboxEntity;
import com.smartecommerce.inventory.outbox.OutboxRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import tools.jackson.databind.json.JsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InventoryService {
    public record StockPage(List<StockResponse> content, int page, int size, long totalElements, int totalPages) {}
    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);
    private final StockRepository stockRepository;
    private final ReservationRepository reservationRepository;
    private final StockMovementRepository movementRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final InventoryOrderStateRepository orderStates;
    private final OutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;
    private final int lowStockThreshold;

    public InventoryService(StockRepository stockRepository,
                            ReservationRepository reservationRepository,
                            StockMovementRepository movementRepository,
                            ProcessedEventRepository processedEventRepository,
                            InventoryOrderStateRepository orderStates,
                            OutboxRepository outboxRepository,
                            JsonMapper jsonMapper,
                            @Value("${inventory.low-stock-threshold:5}") int lowStockThreshold) {
        this.stockRepository = stockRepository;
        this.reservationRepository = reservationRepository;
        this.movementRepository = movementRepository;
        this.processedEventRepository = processedEventRepository;
        this.orderStates = orderStates;
        this.outboxRepository = outboxRepository;
        this.jsonMapper = jsonMapper;
        this.lowStockThreshold = lowStockThreshold;
    }

    @Transactional
    boolean markProcessed(String eventId, String eventType) {
        if (processedEventRepository.existsById(eventId)) return false;
        processedEventRepository.save(new ProcessedEventEntity(eventId, eventType));
        return true;
    }

    @Transactional
    public void createStock(String eventId, String eventType, ProductCreated payload) {
        if (!markProcessed(eventId, eventType)) return;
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
            throw new StockNotFoundException("Stock not found");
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
        if (!sellerId.equals(stock.getSellerId())) throw new StockNotFoundException("Stock not found");
        return toResponse(stock);
    }

    @Transactional(readOnly = true)
    public StockPage listOwnStock(String sellerId, String role, int page, int size) {
        requireSeller(role);
        validatePagination(page, size);
        return toPage(stockRepository.findBySellerId(
                sellerId, PageRequest.of(page, size, Sort.by("productId"))));
    }

    @Transactional(readOnly = true)
    public StockPage listLowStock(String sellerId, String role, int page, int size) {
        requireSeller(role);
        validatePagination(page, size);
        return toPage(stockRepository.findBySellerIdAndAvailableQuantityLessThanEqual(
                sellerId, lowStockThreshold, PageRequest.of(page, size, Sort.by("productId"))));
    }

    @Transactional(readOnly = true)
    public StockPage listAll(String role, int page, int size) {
        requireAdmin(role);
        validatePagination(page, size);
        return toPage(stockRepository.findAll(PageRequest.of(page, size, Sort.by("productId"))));
    }

    @Transactional(readOnly = true)
    public StockPage monitor(String role, String sellerId, Integer maxQuantity, int page, int size) {
        requireAdmin(role);
        if ((maxQuantity != null && maxQuantity < 0)) {
            throw new IllegalArgumentException("Invalid inventory filter or pagination");
        }
        validatePagination(page, size);
        Specification<StockEntity> specification = (root, query, builder) -> {
            List<jakarta.persistence.criteria.Predicate> filters = new ArrayList<>();
            if (sellerId != null && !sellerId.isBlank()) filters.add(builder.equal(root.get("sellerId"), sellerId));
            if (maxQuantity != null) filters.add(builder.lessThanOrEqualTo(root.get("availableQuantity"), maxQuantity));
            return builder.and(filters.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
        var result = stockRepository.findAll(specification, PageRequest.of(page, size, Sort.by("productId")));
        return toPage(result);
    }

    private static void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid pagination");
        }
    }

    private StockPage toPage(Page<StockEntity> result) {
        return new StockPage(result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional
    public void reserve(String eventId, UUID correlationId, String eventType, OrderPlaced payload) {
        log.info("Processing inventory event {} correlationId={}", eventType, correlationId);
        if (!markProcessed(eventId, eventType)) return;
        InventoryOrderState state = orderState(payload.orderId());
        if (state.isReleaseRequested()) return;
        if (payload.items() == null || payload.items().isEmpty()) {
            publishReservationFailure(payload.orderId(), null, 0, "OrderPlaced contains no items",
                    correlationId, state);
            return;
        }

        Map<String, Integer> quantities;
        try {
            quantities = aggregate(payload.items());
        } catch (IllegalArgumentException exception) {
            publishReservationFailure(
                    payload.orderId(), null, 0, exception.getMessage(), correlationId, state);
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
                    "Insufficient stock", correlationId, state);
            return;
        }

        for (StockEntity stock : locked) {
            int quantity = quantities.get(stock.getProductId());
            stock.setAvailableQuantity(stock.getAvailableQuantity() - quantity);
            stockRepository.save(stock);
            reservationRepository.save(new ReservationEntity(payload.orderId(), stock.getProductId(), quantity));
            movementRepository.save(new StockMovementEntity(
                    stock.getProductId(), "RESERVED", -quantity, payload.orderId()));
            publishStockReserved(payload.orderId(), stock.getProductId(), quantity, correlationId, state);
        }
    }

    @Transactional
    public void release(String eventId, String eventType, String orderId, String reason,
                        UUID correlationId) {
        log.info("Processing inventory event {} correlationId={}", eventType, correlationId);
        if (!markProcessed(eventId, eventType)) return;
        InventoryOrderState state = orderState(orderId);
        if (state.isReleaseRequested()) return;
        state.requestRelease();
        for (ReservationEntity reservation :
                reservationRepository.findByOrderIdAndStatus(orderId, "RESERVED")) {
            if (stockRepository.addAvailableQuantity(
                    reservation.getProductId(), reservation.getQuantity(), Instant.now()) != 1) {
                throw new IllegalStateException("Reserved product stock is missing");
            }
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
                    jsonMapper.writeValueAsString(event), orderId, state.nextSequence()));
        }
        UUID completedId = UUID.randomUUID();
        EventEnvelope<StockReleaseCompleted> completed = new EventEnvelope<>(
                completedId, EventTypes.STOCK_RELEASE_COMPLETED, Instant.now(), correlationId, 1,
                new StockReleaseCompleted(orderId, reason));
        outboxRepository.save(new OutboxEntity(UUID.randomUUID().toString(), completedId.toString(),
                EventTypes.STOCK_RELEASE_COMPLETED, TopicConstants.INVENTORY_TOPIC,
                jsonMapper.writeValueAsString(completed), orderId, state.nextSequence()));
    }

    private InventoryOrderState orderState(String orderId) {
        if (orderId == null || orderId.isBlank() || orderId.length() > 36) {
            throw new IllegalArgumentException("Invalid order ID");
        }
        orderStates.ensureExists(orderId);
        return orderStates.lockByOrderId(orderId).orElseThrow(() ->
                new IllegalStateException("Inventory order state missing"));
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
                                      UUID correlationId, InventoryOrderState state) {
        UUID eventId = UUID.randomUUID();
        EventEnvelope<StockReserved> event = new EventEnvelope<>(
                eventId, EventTypes.STOCK_RESERVED, Instant.now(),
                correlationId, 1, new StockReserved(orderId, productId, quantity));
        outboxRepository.save(new OutboxEntity(
                UUID.randomUUID().toString(), eventId.toString(),
                EventTypes.STOCK_RESERVED, TopicConstants.INVENTORY_TOPIC,
                jsonMapper.writeValueAsString(event), orderId, state.nextSequence()));
    }

    private void publishReservationFailure(String orderId, String productId, int quantity,
                                           String reason, UUID correlationId, InventoryOrderState state) {
        UUID eventId = UUID.randomUUID();
        EventEnvelope<StockReservationFailed> event = new EventEnvelope<>(
                eventId, EventTypes.STOCK_RESERVATION_FAILED, Instant.now(),
                correlationId, 1,
                new StockReservationFailed(orderId,
                        productId == null ? "" : productId, quantity, reason));
        outboxRepository.save(new OutboxEntity(
                UUID.randomUUID().toString(), eventId.toString(),
                EventTypes.STOCK_RESERVATION_FAILED, TopicConstants.INVENTORY_TOPIC,
                jsonMapper.writeValueAsString(event), orderId, state.nextSequence()));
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
