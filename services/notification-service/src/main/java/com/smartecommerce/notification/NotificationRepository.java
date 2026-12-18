package com.smartecommerce.notification;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationRepository {
    public record Notification(String id, String type, String recipient, String subject,
                               String body, String relatedId, Instant createdAt) {}
    public record Page(List<Notification> content, int page, int size, long totalElements, long totalPages) {}

    private final JdbcTemplate db;

    public NotificationRepository(JdbcTemplate db) {
        this.db = db;
    }

    public boolean markEvent(UUID id, String type) {
        return db.update("INSERT IGNORE INTO processed_events(event_id,event_type,processed_at) VALUES (?,?,?)",
                id.toString(), type, Timestamp.from(Instant.now())) == 1;
    }

    public void rememberRecipient(String order, String customer) {
        db.update("INSERT INTO order_recipients(order_id,customer_id) VALUES (?,?) "
                + "ON DUPLICATE KEY UPDATE order_id=order_id", order, customer);
        if (!recipient(order).equals(customer)) {
            throw new IllegalStateException("Conflicting order recipient");
        }
    }

    public String recipient(String order) {
        return db.query("SELECT customer_id FROM order_recipients WHERE order_id=?",
                (r, n) -> r.getString(1), order).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Order recipient not yet available"));
    }

    public void save(UUID event, String type, String customer, String subject, String body, String order) {
        db.update("INSERT INTO notifications(id,event_id,type,recipient,subject,body,related_id,created_at) "
                        + "VALUES (?,?,?,?,?,?,?,?)", UUID.randomUUID().toString(), event.toString(),
                type, customer, subject, body, order, Timestamp.from(Instant.now()));
    }

    public Page list(int page, int size) {
        return list(page, size, null, null);
    }

    public Page list(int page, int size, String type, String recipient) {
        List<String> conditions = new java.util.ArrayList<>();
        List<Object> parameters = new java.util.ArrayList<>();
        if (type != null) {
            conditions.add("type=?");
            parameters.add(type);
        }
        if (recipient != null) {
            conditions.add("recipient=?");
            parameters.add(recipient);
        }
        String filter = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        Long count = db.queryForObject("SELECT COUNT(*) FROM notifications" + filter, Long.class, parameters.toArray());
        if (count == null) throw new IllegalStateException("Notification count unavailable");
        parameters.add(size);
        parameters.add((long) page * size);
        List<Notification> records = db.query("SELECT id,type,recipient,subject,body,related_id,created_at "
                        + "FROM notifications" + filter + " ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                (r, n) -> new Notification(r.getString(1), r.getString(2), r.getString(3),
                        r.getString(4), r.getString(5), r.getString(6), r.getTimestamp(7).toInstant()),
                parameters.toArray());
        return new Page(records, page, size, count, (count + size - 1) / size);
    }
}
