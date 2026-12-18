package com.smartecommerce.payment.repository;

import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.StockReserved;
import com.smartecommerce.payment.model.PaymentModels.OrderSnapshot;
import com.smartecommerce.payment.model.PaymentModels.IdempotencyRecord;
import com.smartecommerce.payment.model.PaymentModels.Payment;
import com.smartecommerce.payment.model.PaymentModels.PendingOutbox;
import com.smartecommerce.payment.model.PaymentModels.PaymentPage;
import com.smartecommerce.payment.model.PaymentModels.Status;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository {
    boolean markProcessed(String eventId, String eventType);
    void saveOrderSnapshot(OrderPlaced order, String correlationId);
    void markOrderCancelled(OrderCancelled order);
    void recordStockReserved(StockReserved reservation);
    Optional<OrderSnapshot> findOrder(String orderId, boolean lock);
    Optional<Payment> findPaymentForOrder(String orderId, boolean lock);
    Optional<Payment> findPayment(String paymentId, boolean lock);
    Optional<IdempotencyRecord> findIdempotentResponse(String orderId, String key);
    void insertPayment(Payment payment);
    void savePayment(Payment payment);
    void saveIdempotentResponse(String orderId, String key, String operation, String paymentId, String response);
    void appendOutbox(String eventId, String eventType, String orderId, String payload);
    List<PendingOutbox> lockPendingOutbox(int limit);
    void markOutboxPublished(String eventId);
    PaymentPage monitor(Status status, String orderId, int page, int size);
}
