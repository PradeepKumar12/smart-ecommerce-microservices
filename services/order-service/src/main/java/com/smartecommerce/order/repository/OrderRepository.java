package com.smartecommerce.order.repository;

import com.smartecommerce.order.model.OrderModels.CartItem;
import com.smartecommerce.order.model.OrderModels.Item;
import com.smartecommerce.order.model.OrderModels.Order;
import com.smartecommerce.order.model.OrderModels.Sale;
import com.smartecommerce.order.model.OrderModels.SellerOrder;
import com.smartecommerce.order.model.OrderModels.Status;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
public class OrderRepository {
    public record ExpiredOrder(String id, String correlationId) {}
    private final JdbcTemplate db;
    private final OrderHeaderJpaRepository headers;

    OrderRepository(JdbcTemplate db, OrderHeaderJpaRepository headers) {
        this.db = db;
        this.headers = headers;
    }

    public void lockCart(String customer) {
        db.update("INSERT INTO carts(customer_id) VALUES (?) ON DUPLICATE KEY UPDATE customer_id=customer_id", customer);
        db.queryForObject("SELECT customer_id FROM carts WHERE customer_id=? FOR UPDATE", String.class, customer);
    }

    public List<CartItem> cart(String customer) {
        return db.query("SELECT product_id, quantity FROM cart_items WHERE customer_id=? ORDER BY product_id",
                (r, n) -> new CartItem(r.getString(1), r.getInt(2)), customer);
    }

    public boolean hasCartItem(String customer, String product) {
        Integer count = db.queryForObject("SELECT COUNT(*) FROM cart_items WHERE customer_id=? AND product_id=?",
                Integer.class, customer, product);
        return count != null && count > 0;
    }

    public void addCartItem(String customer, String product, int quantity) {
        db.update("INSERT INTO cart_items(customer_id,product_id,quantity) VALUES (?,?,?)", customer, product, quantity);
    }

    public void updateCartItem(String customer, String product, int quantity) {
        db.update("UPDATE cart_items SET quantity=? WHERE customer_id=? AND product_id=?", quantity, customer, product);
    }

    public void removeCartItem(String customer, String product) {
        db.update("DELETE FROM cart_items WHERE customer_id=? AND product_id=?", customer, product);
    }

    public void clearCart(String customer) { db.update("DELETE FROM cart_items WHERE customer_id=?", customer); }

    public void insertOrder(Order order) {
        db.update("INSERT INTO orders(id,customer_id,status,total_amount,paid,refunded_amount,created_at) VALUES (?,?,?,?,?,?,?)",
                order.id(), order.customerId(), order.status().name(), order.totalAmount(),
                false, BigDecimal.ZERO, java.sql.Timestamp.from(order.createdAt()));
        for (Item item : order.items()) {
            db.update("INSERT INTO order_items(id,order_id,product_id,product_name,seller_id,unit_price,quantity,line_total) VALUES (?,?,?,?,?,?,?,?)",
                    UUID.randomUUID().toString(), order.id(), item.productId(), item.productName(),
                    item.sellerId(), item.unitPrice(), item.quantity(), item.lineTotal());
        }
    }

    public void setCorrelation(String id, UUID correlation) {
        db.update("UPDATE orders SET saga_correlation_id=? WHERE id=?", correlation.toString(), id);
    }

    public List<ExpiredOrder> lockExpiredPending(Instant cutoff, int limit) {
        return db.query("SELECT id,saga_correlation_id FROM orders WHERE status='PENDING' AND created_at<? "
                        + "ORDER BY created_at,id LIMIT ? FOR UPDATE SKIP LOCKED",
                (r, n) -> new ExpiredOrder(r.getString(1), r.getString(2)),
                java.sql.Timestamp.from(cutoff), limit);
    }

    public Optional<Order> find(String id, boolean lock) {
        List<Order> result = db.query("SELECT * FROM orders WHERE id=?" + (lock ? " FOR UPDATE" : ""),
                (r, n) -> mapOrder(r), id);
        return result.stream().findFirst().map(o -> new Order(o.id(), o.customerId(), o.status(),
                o.totalAmount(), o.paid(), o.paymentId(), o.refundedAmount(), o.createdAt(), items(o.id())));
    }

    public List<Order> history(String customer, int page, int size) {
        List<Order> orders = headers.findByCustomerIdOrderByCreatedAtDescIdDesc(customer,
                PageRequest.of(page, size)).stream().map(OrderHeader::toOrder).toList();
        return orders.stream().map(o -> new Order(o.id(), o.customerId(), o.status(),
                o.totalAmount(), o.paid(), o.paymentId(), o.refundedAmount(), o.createdAt(), items(o.id()))).toList();
    }

    public long historyCount(String customer) {
        return headers.countByCustomerId(customer);
    }

    public List<SellerOrder> sellerOrders(String seller, int page, int size) {
        List<SellerOrder> orders = db.query("""
                SELECT o.id, o.status, o.created_at FROM orders o
                WHERE EXISTS (SELECT 1 FROM order_items i WHERE i.order_id=o.id AND i.seller_id=?)
                ORDER BY o.created_at DESC,o.id DESC LIMIT ? OFFSET ?
                """, (r, n) -> new SellerOrder(r.getString("id"), Status.valueOf(r.getString("status")),
                r.getTimestamp("created_at").toInstant(), List.of()), seller, size, (long) page * size);
        return orders.stream().map(order -> new SellerOrder(order.id(), order.status(), order.createdAt(),
                db.query("""
                        SELECT * FROM order_items WHERE order_id=? AND seller_id=? ORDER BY product_id
                        """, (r, n) -> new Item(r.getString("product_id"), r.getString("product_name"),
                        r.getString("seller_id"), r.getBigDecimal("unit_price"),
                        r.getInt("quantity"), r.getBigDecimal("line_total")), order.id(), seller))).toList();
    }

    public long sellerOrderCount(String seller) {
        Long count = db.queryForObject("""
                SELECT COUNT(*) FROM orders o
                WHERE EXISTS (SELECT 1 FROM order_items i WHERE i.order_id=o.id AND i.seller_id=?)
                """, Long.class, seller);
        if (count == null) throw new IllegalStateException("Seller order count unavailable");
        return count;
    }

    public List<Order> adminOrders(Status status, Boolean paid, int page, int size) {
        List<Object> parameters = new java.util.ArrayList<>();
        String filter = adminOrderFilter(status, paid, parameters);
        parameters.add(size);
        parameters.add((long) page * size);
        List<Order> orders = db.query("SELECT * FROM orders" + filter
                        + " ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                (r, n) -> mapOrder(r), parameters.toArray());
        return orders.stream().map(o -> new Order(o.id(), o.customerId(), o.status(),
                o.totalAmount(), o.paid(), o.paymentId(), o.refundedAmount(), o.createdAt(), items(o.id()))).toList();
    }

    public long adminOrderCount(Status status, Boolean paid) {
        List<Object> parameters = new java.util.ArrayList<>();
        String filter = adminOrderFilter(status, paid, parameters);
        Long count = db.queryForObject("SELECT COUNT(*) FROM orders" + filter, Long.class, parameters.toArray());
        if (count == null) throw new IllegalStateException("Order count unavailable");
        return count;
    }

    private String adminOrderFilter(Status status, Boolean paid, List<Object> parameters) {
        List<String> conditions = new java.util.ArrayList<>();
        if (status != null) {
            conditions.add("status=?");
            parameters.add(status.name());
        }
        if (paid != null) {
            conditions.add("paid=?");
            parameters.add(paid);
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    private List<Item> items(String orderId) {
        return db.query("SELECT * FROM order_items WHERE order_id=? ORDER BY product_id",
                (r, n) -> new Item(r.getString("product_id"), r.getString("product_name"),
                        r.getString("seller_id"), r.getBigDecimal("unit_price"),
                        r.getInt("quantity"), r.getBigDecimal("line_total")), orderId);
    }

    private Order mapOrder(ResultSet r) throws SQLException {
        return new Order(r.getString("id"), r.getString("customer_id"),
                Status.valueOf(r.getString("status")), r.getBigDecimal("total_amount"),
                r.getBoolean("paid"), r.getString("payment_id"), r.getBigDecimal("refunded_amount"),
                r.getTimestamp("created_at").toInstant(), List.of());
    }

    public void status(String orderId, Status status) {
        db.update("UPDATE orders SET status=? WHERE id=?", status.name(), orderId);
    }

    public void markPaid(String orderId, String paymentId) {
        db.update("UPDATE orders SET paid=TRUE,payment_id=? WHERE id=?", paymentId, orderId);
    }

    public void addRefund(String orderId, BigDecimal amount) {
        db.update("UPDATE orders SET refunded_amount=refunded_amount+? WHERE id=?", amount, orderId);
    }

    public Map<String, BigDecimal> priorRefunds(String orderId) {
        return db.query("SELECT seller_id, SUM(amount) amount FROM seller_refunds WHERE order_id=? GROUP BY seller_id",
                r -> {
                    Map<String, BigDecimal> result = new java.util.HashMap<>();
                    while (r.next()) result.put(r.getString(1), r.getBigDecimal(2));
                    return result;
                }, orderId);
    }

    public void insertRefund(String eventId, String orderId, String sellerId, BigDecimal amount) {
        db.update("INSERT INTO seller_refunds(event_id,order_id,seller_id,amount) VALUES (?,?,?,?)",
                eventId, orderId, sellerId, amount);
    }

    public boolean markEvent(String id, String type) {
        return db.update("INSERT IGNORE INTO processed_events(event_id,event_type,processed_at) VALUES (?,?,?)",
                id, type, java.sql.Timestamp.from(Instant.now())) == 1;
    }

    public void outbox(String id, String aggregate, String type, String topic, String payload) {
        db.update("UPDATE orders SET event_sequence=event_sequence+1 WHERE id=?", aggregate);
        Long sequence = db.queryForObject("SELECT event_sequence FROM orders WHERE id=?", Long.class, aggregate);
        db.update("INSERT INTO outbox_events(event_id,aggregate_id,aggregate_sequence,event_type,topic,payload,created_at) VALUES (?,?,?,?,?,?,?)",
                id, aggregate, sequence, type, topic, payload, java.sql.Timestamp.from(Instant.now()));
    }

    public List<Sale> sales(String sellerId) {
        return db.query("""
                SELECT o.id, o.created_at, SUM(i.quantity) quantity, SUM(i.line_total) gross,
                    COALESCE((SELECT SUM(r.amount) FROM seller_refunds r
                              WHERE r.order_id=o.id AND r.seller_id=?),0) refunds
                FROM orders o JOIN order_items i ON i.order_id=o.id
                WHERE i.seller_id=? AND o.paid=TRUE AND o.status <> 'CANCELLED'
                GROUP BY o.id, o.created_at ORDER BY o.created_at,o.id
                """, (r, n) -> new Sale(r.getString("id"), r.getTimestamp("created_at").toInstant(),
                r.getLong("quantity"), r.getBigDecimal("gross"), r.getBigDecimal("refunds")), sellerId, sellerId);
    }

    public List<Sale> platformSales() {
        return db.query("""
                SELECT o.id, o.created_at, SUM(i.quantity) quantity, SUM(i.line_total) gross,
                    COALESCE((SELECT SUM(r.amount) FROM seller_refunds r WHERE r.order_id=o.id),0) refunds
                FROM orders o JOIN order_items i ON i.order_id=o.id
                WHERE o.paid=TRUE AND o.status <> 'CANCELLED'
                GROUP BY o.id, o.created_at ORDER BY o.created_at,o.id
                """, (r, n) -> new Sale(r.getString("id"), r.getTimestamp("created_at").toInstant(),
                r.getLong("quantity"), r.getBigDecimal("gross"), r.getBigDecimal("refunds")));
    }
}
