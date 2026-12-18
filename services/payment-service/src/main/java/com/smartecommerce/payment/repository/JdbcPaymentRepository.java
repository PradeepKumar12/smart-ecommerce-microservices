package com.smartecommerce.payment.repository;

import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.StockReserved;
import com.smartecommerce.payment.model.PaymentModels.OrderSnapshot;
import com.smartecommerce.payment.model.PaymentModels.IdempotencyRecord;
import com.smartecommerce.payment.model.PaymentModels.Payment;
import com.smartecommerce.payment.model.PaymentModels.PendingOutbox;
import com.smartecommerce.payment.model.PaymentModels.Status;
import com.smartecommerce.payment.model.PaymentModels.PaymentMonitor;
import com.smartecommerce.payment.model.PaymentModels.PaymentPage;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPaymentRepository implements PaymentRepository {
    private static final RowMapper<OrderSnapshot> ORDER_MAPPER = (row, index) ->
            new OrderSnapshot(row.getString("order_id"), row.getString("customer_id"),
                    row.getBigDecimal("amount"), row.getBoolean("stock_reserved"),
                    row.getBoolean("cancelled"),
                    row.getString("correlation_id"));
    private static final RowMapper<Payment> PAYMENT_MAPPER = JdbcPaymentRepository::payment;

    private final JdbcTemplate db;

    public JdbcPaymentRepository(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    public PaymentPage monitor(Status status, String orderId, int page, int size) {
        List<String> conditions = new java.util.ArrayList<>();
        List<Object> parameters = new java.util.ArrayList<>();
        if (status != null) {
            conditions.add("status=?");
            parameters.add(status.name());
        }
        if (orderId != null) {
            conditions.add("order_id=?");
            parameters.add(orderId);
        }
        String filter = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        Long count = db.queryForObject("SELECT COUNT(*) FROM payments" + filter, Long.class, parameters.toArray());
        if (count == null) throw new IllegalStateException("Payment count unavailable");
        parameters.add(size);
        parameters.add((long) page * size);
        List<PaymentMonitor> payments = db.query("SELECT id,order_id,amount,status,created_at,updated_at "
                        + "FROM payments" + filter + " ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                (r, n) -> new PaymentMonitor(r.getString("id"), r.getString("order_id"),
                        r.getBigDecimal("amount"), Status.valueOf(r.getString("status")),
                        r.getTimestamp("created_at").toInstant(), r.getTimestamp("updated_at").toInstant()),
                parameters.toArray());
        return new PaymentPage(payments, page, size, count,
                (int) Math.min(Integer.MAX_VALUE, (count + size - 1) / size));
    }

    @Override
    public boolean markProcessed(String eventId, String eventType) {
        return db.update("""
                INSERT IGNORE INTO processed_events(event_id,event_type,processed_at)
                VALUES(?,?,UTC_TIMESTAMP(6))
                """, eventId, eventType) == 1;
    }

    @Override
    public void saveOrderSnapshot(OrderPlaced order, String correlationId) {
        db.update("""
                INSERT IGNORE INTO payment_orders
                    (order_id,customer_id,amount,expected_items,stock_reserved,correlation_id,created_at,updated_at)
                VALUES(?,?,?,?,FALSE,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))
                """, order.orderId(), order.customerId(), order.totalAmount(), order.items().size(), correlationId);

        OrderSnapshot stored = findOrder(order.orderId(), false).orElseThrow();
        if (!stored.customerId().equals(order.customerId())
                || stored.amount().compareTo(order.totalAmount()) != 0) {
            throw new IllegalStateException("Conflicting order snapshot received");
        }

        for (var item : order.items()) {
            db.update("""
                    INSERT IGNORE INTO payment_order_items(order_id,product_id,quantity)
                    VALUES(?,?,?)
                    """, order.orderId(), item.productId(), item.quantity());
            Integer quantity = db.queryForObject("""
                    SELECT quantity FROM payment_order_items WHERE order_id=? AND product_id=?
                    """, Integer.class, order.orderId(), item.productId());
            if (quantity == null || quantity != item.quantity()) {
                throw new IllegalStateException("Conflicting order item snapshot received");
            }
        }

        Integer itemCount = db.queryForObject(
                "SELECT COUNT(*) FROM payment_order_items WHERE order_id=?",
                Integer.class, order.orderId());
        if (itemCount == null || itemCount != order.items().size()) {
            throw new IllegalStateException("Conflicting order item count received");
        }
        refreshStockReserved(order.orderId());
    }

    @Override
    public void markOrderCancelled(com.smartecommerce.contracts.events.OrderCancelled order) {
        int changed = db.update("""
                UPDATE payment_orders SET cancelled=TRUE,updated_at=UTC_TIMESTAMP(6)
                WHERE order_id=?
                """, order.orderId());
        if (changed != 1) throw new IllegalStateException("Cancellation refers to unknown order");
    }

    @Override
    public void recordStockReserved(StockReserved reservation) {
        db.update("""
                INSERT IGNORE INTO stock_reservations(order_id,product_id,quantity,reserved_at)
                VALUES(?,?,?,UTC_TIMESTAMP(6))
                """, reservation.orderId(), reservation.productId(), reservation.quantity());
        Integer quantity = db.queryForObject("""
                SELECT quantity FROM stock_reservations WHERE order_id=? AND product_id=?
                """, Integer.class, reservation.orderId(), reservation.productId());
        if (quantity == null || quantity != reservation.quantity()) {
            throw new IllegalStateException("Conflicting stock reservation received");
        }

        if (findOrder(reservation.orderId(), false).isPresent()) {
            Integer expectedQuantity = db.queryForObject("""
                    SELECT quantity FROM payment_order_items WHERE order_id=? AND product_id=?
                    """, Integer.class, reservation.orderId(), reservation.productId());
            if (expectedQuantity == null || expectedQuantity != reservation.quantity()) {
                throw new IllegalStateException("Stock reservation does not match the order");
            }
            refreshStockReserved(reservation.orderId());
        }
    }

    @Override
    public Optional<OrderSnapshot> findOrder(String orderId, boolean lock) {
        String sql = """
                SELECT order_id,customer_id,amount,stock_reserved,cancelled,correlation_id
                FROM payment_orders WHERE order_id=?
                """ + (lock ? " FOR UPDATE" : "");
        return db.query(sql, ORDER_MAPPER, orderId).stream().findFirst();
    }

    @Override
    public Optional<Payment> findPaymentForOrder(String orderId, boolean lock) {
        String sql = "SELECT * FROM payments WHERE order_id=?" + (lock ? " FOR UPDATE" : "");
        return db.query(sql, PAYMENT_MAPPER, orderId).stream().findFirst();
    }

    @Override
    public Optional<Payment> findPayment(String paymentId, boolean lock) {
        String sql = "SELECT * FROM payments WHERE id=?" + (lock ? " FOR UPDATE" : "");
        return db.query(sql, PAYMENT_MAPPER, paymentId).stream().findFirst();
    }

    @Override
    public Optional<IdempotencyRecord> findIdempotentResponse(String orderId, String key) {
        return db.query("""
                SELECT operation,response_payload FROM payment_idempotency
                WHERE order_id=? AND idempotency_key=?
                """, (row, index) -> new IdempotencyRecord(row.getString(1), row.getString(2)),
                orderId, key).stream().findFirst();
    }

    @Override
    public void insertPayment(Payment payment) {
        db.update("""
                INSERT INTO payments
                    (id,order_id,amount,status,idempotency_key,failure_reason,created_at,updated_at)
                VALUES(?,?,?,?,?,?,?,?)
                """, payment.id(), payment.orderId(), payment.amount(), payment.status().name(),
                payment.idempotencyKey(), payment.failureReason(), timestamp(payment.createdAt()),
                timestamp(payment.updatedAt()));
    }

    @Override
    public void savePayment(Payment payment) {
        db.update("""
                UPDATE payments SET status=?,idempotency_key=?,failure_reason=?,updated_at=?
                WHERE id=?
                """, payment.status().name(), payment.idempotencyKey(), payment.failureReason(),
                timestamp(payment.updatedAt()), payment.id());
    }

    @Override
    public void saveIdempotentResponse(String orderId, String key, String operation,
                                       String paymentId, String response) {
        db.update("""
                INSERT INTO payment_idempotency
                    (order_id,idempotency_key,operation,payment_id,response_payload,created_at)
                VALUES(?,?,?,?,?,UTC_TIMESTAMP(6))
                """, orderId, key, operation, paymentId, response);
    }

    @Override
    public void appendOutbox(String eventId, String eventType, String orderId, String payload) {
        Long sequence = db.queryForObject("""
                SELECT COALESCE(MAX(aggregate_sequence),0)+1
                FROM outbox_events WHERE aggregate_id=?
                """, Long.class, orderId);
        db.update("""
                INSERT INTO outbox_events
                    (id,event_id,event_type,topic,aggregate_id,aggregate_sequence,payload,created_at)
                VALUES(?,?,?,?,?,?,?,UTC_TIMESTAMP(6))
                """, eventId, eventId, eventType, TopicConstants.PAYMENTS_TOPIC, orderId,
                sequence == null ? 1L : sequence, payload);
    }

    @Override
    public List<PendingOutbox> lockPendingOutbox(int limit) {
        return db.query("""
                SELECT e.event_id,e.aggregate_id,e.topic,e.payload FROM outbox_events e
                WHERE e.published_at IS NULL AND NOT EXISTS (
                    SELECT 1 FROM outbox_events earlier
                    WHERE earlier.aggregate_id=e.aggregate_id
                      AND earlier.published_at IS NULL
                      AND earlier.aggregate_sequence<e.aggregate_sequence
                )
                ORDER BY e.created_at,e.event_id
                LIMIT ? FOR UPDATE SKIP LOCKED
                """, (row, index) -> new PendingOutbox(row.getString("event_id"),
                row.getString("aggregate_id"), row.getString("topic"), row.getString("payload")), limit);
    }

    @Override
    public void markOutboxPublished(String eventId) {
        db.update("UPDATE outbox_events SET published_at=UTC_TIMESTAMP(6) WHERE event_id=?", eventId);
    }

    private void refreshStockReserved(String orderId) {
        db.update("""
                UPDATE payment_orders po SET stock_reserved =
                    (po.expected_items = (
                        SELECT COUNT(*) FROM stock_reservations sr WHERE sr.order_id=po.order_id
                    ) AND NOT EXISTS (
                        SELECT 1 FROM stock_reservations sr
                        LEFT JOIN payment_order_items oi
                          ON oi.order_id=sr.order_id AND oi.product_id=sr.product_id
                        WHERE sr.order_id=po.order_id
                          AND (oi.product_id IS NULL OR oi.quantity<>sr.quantity)
                    )),
                    updated_at=UTC_TIMESTAMP(6)
                WHERE po.order_id=?
                """, orderId);
    }

    private static Payment payment(ResultSet row, int index) throws SQLException {
        return new Payment(row.getString("id"), row.getString("order_id"),
                row.getBigDecimal("amount"), Status.valueOf(row.getString("status")),
                row.getString("idempotency_key"), row.getString("failure_reason"),
                row.getTimestamp("created_at").toInstant(), row.getTimestamp("updated_at").toInstant());
    }

    private static Timestamp timestamp(java.time.Instant instant) {
        return Timestamp.from(instant);
    }
}
