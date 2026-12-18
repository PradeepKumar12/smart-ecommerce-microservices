package com.smartecommerce.order.service;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.OrderConfirmed;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.OrderStatusChanged;
import com.smartecommerce.contracts.events.PaymentRefunded;
import com.smartecommerce.contracts.events.PaymentSucceeded;
import com.smartecommerce.contracts.events.StockReservationFailed;
import com.smartecommerce.contracts.events.StockReleaseCompleted;
import com.smartecommerce.order.model.OrderModels.CartItem;
import com.smartecommerce.order.model.OrderModels.Item;
import com.smartecommerce.order.model.OrderModels.Order;
import com.smartecommerce.order.model.OrderModels.Page;
import com.smartecommerce.order.model.OrderModels.PeriodSales;
import com.smartecommerce.order.model.OrderModels.Sale;
import com.smartecommerce.order.model.OrderModels.Sales;
import com.smartecommerce.order.model.OrderModels.SellerOrder;
import com.smartecommerce.order.model.OrderModels.Status;
import com.smartecommerce.order.product.ProductCatalogClient;
import com.smartecommerce.order.product.ProductQuote;
import com.smartecommerce.order.repository.OrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class OrderService {
    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final BigDecimal MAX_MONEY = new BigDecimal("99999999999999999.99");
    private final OrderRepository repository;
    private final ProductCatalogClient products;
    private final JsonMapper json;

    public OrderService(OrderRepository repository, ProductCatalogClient products, JsonMapper json) {
        this.repository = repository;
        this.products = products;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public List<CartItem> cart(String customer) {
        identity(customer);
        return repository.cart(customer);
    }

    @Transactional
    public void add(String customer, String productId, int quantity) {
        identity(customer);
        productId(productId);
        quantity(quantity);
        repository.lockCart(customer);
        if (repository.hasCartItem(customer, productId)) conflict("Product already in cart");
        repository.addCartItem(customer, productId, quantity);
    }

    @Transactional
    public void update(String customer, String productId, int quantity) {
        identity(customer);
        productId(productId);
        quantity(quantity);
        repository.lockCart(customer);
        if (!repository.hasCartItem(customer, productId)) notFound("Cart item not found");
        repository.updateCartItem(customer, productId, quantity);
    }

    @Transactional
    public void remove(String customer, String productId) {
        identity(customer);
        productId(productId);
        repository.lockCart(customer);
        if (!repository.hasCartItem(customer, productId)) notFound("Cart item not found");
        repository.removeCartItem(customer, productId);
    }

    @Transactional
    public Order checkout(String customer, String correlation) {
        identity(customer);
        UUID correlationId = correlation(correlation);
        repository.lockCart(customer);
        List<CartItem> cart = repository.cart(customer);
        if (cart.isEmpty()) conflict("Cart is empty");
        List<Item> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (CartItem entry : cart) {
            ProductQuote product = products.getActiveProduct(entry.productId(), correlationId);
            if (product.name().length() > 255 || product.sellerId().length() > 36) {
                throw new IllegalArgumentException("Product data exceeds order limits");
            }
            BigDecimal line = money(product.unitPrice().multiply(BigDecimal.valueOf(entry.quantity())));
            total = money(total.add(line));
            items.add(new Item(product.productId(), product.name(), product.sellerId(),
                    money(product.unitPrice()), entry.quantity(), line));
        }
        Order order = new Order(UUID.randomUUID().toString(), customer, Status.PENDING,
                total, false, null, BigDecimal.ZERO.setScale(2), Instant.now(), List.copyOf(items));
        repository.insertOrder(order);
        repository.setCorrelation(order.id(), correlationId);
        var eventItems = items.stream().map(i -> new com.smartecommerce.contracts.events.OrderItem(
                i.productId(), i.quantity())).toList();
        event(order.id(), EventTypes.ORDER_PLACED, correlationId,
                new OrderPlaced(order.id(), customer, total, eventItems));
        repository.clearCart(customer);
        return order;
    }

    @Transactional(readOnly = true)
    public Order details(String customer, String id) {
        identity(customer);
        return owned(customer, id, false);
    }

    @Transactional(readOnly = true)
    public Page<Order> history(String customer, int page, int size) {
        identity(customer);
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid pagination");
        long count = repository.historyCount(customer);
        return new Page<>(repository.history(customer, page, size), page, size,
                count, (int) Math.min(Integer.MAX_VALUE, (count + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public Page<SellerOrder> sellerOrders(String seller, int page, int size) {
        identity(seller);
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid pagination");
        long count = repository.sellerOrderCount(seller);
        return new Page<>(repository.sellerOrders(seller, page, size), page, size,
                count, (int) Math.min(Integer.MAX_VALUE, (count + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public Page<Order> adminOrders(Status status, Boolean paid, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid pagination");
        long count = repository.adminOrderCount(status, paid);
        return new Page<>(repository.adminOrders(status, paid, page, size), page, size,
                count, (int) Math.min(Integer.MAX_VALUE, (count + size - 1) / size));
    }

    @Transactional
    public Order cancel(String customer, String id, String correlation) {
        identity(customer);
        Order order = owned(customer, id, true);
        transition(order, Status.CANCELLED, correlation(correlation));
        return repository.find(id, false).orElseThrow();
    }

    @Transactional
    public void cancelExpired(Duration timeout) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("Invalid order timeout");
        }
        for (OrderRepository.ExpiredOrder expired : repository.lockExpiredPending(Instant.now().minus(timeout), 50)) {
            UUID correlation = correlation(expired.correlationId());
            repository.status(expired.id(), Status.CANCELLED);
            event(expired.id(), EventTypes.ORDER_CANCELLED, correlation,
                    new OrderCancelled(expired.id(), "ORDER_TIMEOUT"));
        }
    }

    @Transactional
    public Order advance(String id, Status target, String correlation) {
        Order order = repository.find(id, true).orElseThrow(() ->
                new OrderException(OrderException.Kind.NOT_FOUND, "Order not found"));
        if ((order.status() != Status.CONFIRMED || target != Status.SHIPPED)
                && (order.status() != Status.SHIPPED || target != Status.DELIVERED)) {
            conflict("Invalid status transition");
        }
        transition(order, target, correlation(correlation));
        return repository.find(id, false).orElseThrow();
    }

    private void transition(Order order, Status target, UUID correlationId) {
        boolean valid = switch (order.status()) {
            case PENDING -> target == Status.CANCELLED || target == Status.CONFIRMED;
            case CONFIRMED -> target == Status.CANCELLED || target == Status.SHIPPED;
            case SHIPPED -> target == Status.DELIVERED;
            case DELIVERED, CANCELLED -> false;
        };
        if (!valid) conflict("Invalid status transition");
        repository.status(order.id(), target);
        if (target == Status.CANCELLED) {
            event(order.id(), EventTypes.ORDER_CANCELLED, correlationId,
                    new OrderCancelled(order.id(), "CUSTOMER_CANCELLED"));
        } else if (target == Status.CONFIRMED) {
            event(order.id(), EventTypes.ORDER_CONFIRMED, correlationId,
                    new OrderConfirmed(order.id(), order.customerId()));
        } else {
            event(order.id(), EventTypes.ORDER_STATUS_CHANGED, correlationId,
                    new OrderStatusChanged(order.id(), order.customerId(), target.name()));
        }
    }

    @Transactional
    public void paymentSucceeded(EventEnvelope<PaymentSucceeded> event) {
        validateEnvelope(event, EventTypes.PAYMENT_SUCCEEDED);
        PaymentSucceeded payment = event.payload();
        if (payment == null || payment.paymentId() == null || payment.paymentId().isBlank()
                || payment.paymentId().length() > 36 || payment.orderId() == null) {
            throw new IllegalArgumentException("Invalid payment event");
        }
        Order order = repository.find(payment.orderId(), true).orElseThrow(() ->
                new IllegalStateException("Payment refers to unknown order"));
        if (!repository.markEvent(event.eventId().toString(), event.eventType())) return;
        if (payment.amount() == null || money(payment.amount()).compareTo(order.totalAmount()) != 0) {
            throw new IllegalArgumentException("Payment amount does not match order");
        }
        if (order.paid()) {
            if (!payment.paymentId().equals(order.paymentId())) conflict("Order already paid by another payment");
            return;
        }
        repository.markPaid(order.id(), payment.paymentId());
        if (order.status() == Status.PENDING) transition(order, Status.CONFIRMED, event.correlationId());
    }

    @Transactional
    public void stockReservationFailed(EventEnvelope<StockReservationFailed> event) {
        validateEnvelope(event, EventTypes.STOCK_RESERVATION_FAILED);
        StockReservationFailed failure = event.payload();
        if (failure == null || failure.orderId() == null || failure.orderId().isBlank()) {
            throw new IllegalArgumentException("Invalid stock reservation failure");
        }
        Order order = repository.find(failure.orderId(), true).orElseThrow(() ->
                new IllegalStateException("Reservation failure refers to unknown order"));
        if (!repository.markEvent(event.eventId().toString(), event.eventType())) return;
        if (order.status() == Status.CANCELLED) return;
        if (order.status() != Status.PENDING || order.paid()) {
            throw new IllegalStateException("Reservation failure conflicts with order state");
        }
        repository.status(order.id(), Status.CANCELLED);
        event(order.id(), EventTypes.ORDER_CANCELLED, event.correlationId(),
                new OrderCancelled(order.id(), "STOCK_RESERVATION_FAILED"));
    }

    @Transactional
    public void stockReleaseCompleted(EventEnvelope<StockReleaseCompleted> event) {
        validateEnvelope(event, EventTypes.STOCK_RELEASE_COMPLETED);
        StockReleaseCompleted completed = event.payload();
        if (completed == null || completed.orderId() == null || completed.orderId().isBlank()
                || completed.reason() == null) {
            throw new IllegalArgumentException("Invalid stock release completion");
        }
        if (!"PAYMENT_FAILED".equals(completed.reason())) return;
        Order order = repository.find(completed.orderId(), true).orElseThrow(() ->
                new IllegalStateException("Stock release refers to unknown order"));
        if (!repository.markEvent(event.eventId().toString(), event.eventType())) return;
        if (order.status() == Status.CANCELLED) return;
        if (order.status() != Status.PENDING && order.status() != Status.CONFIRMED) {
            throw new IllegalStateException("Payment failure conflicts with order state");
        }
        repository.status(order.id(), Status.CANCELLED);
        event(order.id(), EventTypes.ORDER_CANCELLED, event.correlationId(),
                new OrderCancelled(order.id(), "PAYMENT_FAILED"));
    }

    @Transactional
    public void paymentRefunded(EventEnvelope<PaymentRefunded> event) {
        validateEnvelope(event, EventTypes.PAYMENT_REFUNDED);
        PaymentRefunded payment = event.payload();
        if (payment == null || payment.orderId() == null || payment.paymentId() == null) {
            throw new IllegalArgumentException("Invalid refund event");
        }
        Order order = repository.find(payment.orderId(), true).orElseThrow(() ->
                new IllegalStateException("Refund refers to unknown order"));
        if (!repository.markEvent(event.eventId().toString(), event.eventType())) return;
        if (!order.paid() || !payment.paymentId().equals(order.paymentId())) {
            throw new IllegalStateException("Refund has no matching successful payment");
        }
        BigDecimal amount = money(payment.amount());
        if (amount.signum() <= 0 || order.refundedAmount().add(amount).compareTo(order.totalAmount()) > 0) {
            throw new IllegalArgumentException("Invalid refund amount");
        }
        Map<String, BigDecimal> subtotals = new TreeMap<>();
        for (Item item : order.items()) subtotals.merge(item.sellerId(), item.lineTotal(), BigDecimal::add);
        var allocation = RefundAllocator.allocate(amount, subtotals, repository.priorRefunds(order.id()));
        allocation.forEach((seller, value) -> repository.insertRefund(event.eventId().toString(),
                order.id(), seller, value));
        repository.addRefund(order.id(), amount);
    }

    @Transactional(readOnly = true)
    public Sales sales(String seller) {
        identity(seller);
        return summarizeSales(repository.sales(seller));
    }

    @Transactional(readOnly = true)
    public Sales platformSales() {
        return summarizeSales(repository.platformSales());
    }

    private Sales summarizeSales(List<Sale> sales) {
        return new Sales(sales.stream().mapToLong(Sale::quantity).sum(), sales.size(),
                sum(sales, false), sum(sales, true), sum(sales, false).subtract(sum(sales, true)),
                periods(sales, false), periods(sales, true));
    }

    private List<PeriodSales> periods(List<Sale> sales, boolean monthly) {
        Map<String, List<Sale>> groups = new TreeMap<>();
        for (Sale sale : sales) {
            String date = sale.createdAt().atZone(ZoneOffset.UTC).toLocalDate().toString();
            groups.computeIfAbsent(monthly ? date.substring(0, 7) : date, ignored -> new ArrayList<>()).add(sale);
        }
        return groups.entrySet().stream().map(e -> new PeriodSales(e.getKey(),
                e.getValue().stream().mapToLong(Sale::quantity).sum(), e.getValue().size(),
                sum(e.getValue(), false), sum(e.getValue(), true),
                sum(e.getValue(), false).subtract(sum(e.getValue(), true)))).toList();
    }

    private BigDecimal sum(List<Sale> sales, boolean refunds) {
        return sales.stream().map(s -> refunds ? s.refunds() : s.gross())
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    private Order owned(String customer, String id, boolean lock) {
        return repository.find(id, lock).filter(o -> o.customerId().equals(customer)).orElseThrow(() ->
                new OrderException(OrderException.Kind.NOT_FOUND, "Order not found"));
    }

    private void event(String aggregate, String type, UUID correlation, Object payload) {
        log.info("Recording order event {} correlationId={}", type, correlation);
        UUID id = UUID.randomUUID();
        EventEnvelope<Object> envelope = new EventEnvelope<>(id, type, Instant.now(), correlation, 1, payload);
        repository.outbox(id.toString(), aggregate, type, TopicConstants.ORDERS_TOPIC,
                json.writeValueAsString(envelope));
    }

    private static void validateEnvelope(EventEnvelope<?> event, String type) {
        if (event == null || event.eventId() == null || event.correlationId() == null
                || event.occurredAt() == null || event.version() != 1 || !type.equals(event.eventType())) {
            throw new IllegalArgumentException("Invalid event envelope");
        }
    }
    private static UUID correlation(String value) {
        if (value == null || value.isBlank()) return UUID.randomUUID();
        try { return UUID.fromString(value); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Invalid correlation ID"); }
    }
    private static BigDecimal money(BigDecimal amount) {
        if (amount == null || amount.signum() < 0) throw new IllegalArgumentException("Invalid money amount");
        try {
            BigDecimal normalized = amount.setScale(2);
            if (normalized.compareTo(MAX_MONEY) > 0) throw new IllegalArgumentException("Amount exceeds limit");
            return normalized;
        } catch (ArithmeticException ex) { throw new IllegalArgumentException("Amount must use whole cents", ex); }
    }
    private static void identity(String identity) {
        if (identity == null || identity.isBlank() || identity.length() > 36)
            throw new OrderException(OrderException.Kind.FORBIDDEN, "Trusted identity required");
    }
    private static void productId(String id) {
        try {
            if (id == null || !UUID.fromString(id).toString().equals(id))
                throw new IllegalArgumentException("Invalid product ID");
        } catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Invalid product ID", ex); }
    }
    private static void quantity(int quantity) {
        if (quantity <= 0 || quantity > 10000) throw new IllegalArgumentException("Invalid quantity");
    }
    private static void conflict(String message) { throw new OrderException(OrderException.Kind.CONFLICT, message); }
    private static void notFound(String message) { throw new OrderException(OrderException.Kind.NOT_FOUND, message); }
}
