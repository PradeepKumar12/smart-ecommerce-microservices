package com.smartecommerce.product.event;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.RoleConstants;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.AccountStatusChanged;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
public class AccountStatusProjector {
    private final JdbcTemplate db;
    private final JsonMapper json;

    public AccountStatusProjector(JdbcTemplate db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    @KafkaListener(topics = TopicConstants.USERS_TOPIC, groupId = "product-service")
    @Transactional
    public void receive(String message) {
        var node = json.readTree(message);
        if (node == null || !node.hasNonNull("eventType")) throw new IllegalArgumentException("Missing event type");
        if (!EventTypes.ACCOUNT_STATUS_CHANGED.equals(node.get("eventType").asString())) return;
        EventEnvelope<AccountStatusChanged> event = json.readValue(message, new TypeReference<>() {});
        AccountStatusChanged change = event.payload();
        if (event.eventId() == null || event.correlationId() == null || event.occurredAt() == null
                || event.version() != 1 || change == null || change.userId() == null || change.userId().isBlank()
                || change.userId().length() > 36 || change.role() == null || change.status() == null
                || !Set.of(RoleConstants.ROLE_SELLER, RoleConstants.ROLE_CUSTOMER).contains(change.role())
                || !Set.of("ACTIVE", "DISABLED", "SUSPENDED").contains(change.status()) || change.revision() < 1) {
            throw new IllegalArgumentException("Invalid account status event");
        }
        if (db.update("INSERT IGNORE INTO processed_user_events(event_id) VALUES (?)",
                event.eventId().toString()) == 0) return;
        if (!RoleConstants.ROLE_SELLER.equals(change.role())) return;
        db.update("""
                INSERT INTO seller_account_state(seller_id,status,revision) VALUES (?,?,?)
                ON DUPLICATE KEY UPDATE
                    status=IF(revision < VALUES(revision),VALUES(status),status),
                    revision=GREATEST(revision,VALUES(revision))
                """, change.userId(), change.status(), change.revision());
    }
}
