package com.eventflow.repository;

import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.MessageDelivery;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface MessageDeliveryRepository {
    MessageDelivery save(MessageDelivery delivery);
    Optional<MessageDelivery> findRealtimeDelivery(String messageId, String subscriberId);
    List<MessageDelivery> findPendingBySubscriber(String subscriberId);
    List<MessageDelivery> findUnacknowledgedBySubscriber(String subscriberId);
    List<MessageDelivery> findUnacknowledgedBySubscription(String subscriptionId);
    void updateDeliveryStatus(String deliveryId, DeliveryStatus status);
    List<String> findDueOutboundIds(DeliveryChannel channel, long now, int limit);
    Optional<MessageDelivery.DeliveryAttempt> claim(String deliveryId, DeliveryChannel channel, long now, long leaseUntil,
            int maxAttempts);
    List<MessageDelivery> findDueRealtime(List<String> subscribers, long now, int limit);
    void finishAttempt(MessageDelivery.DeliveryAttempt attempt, DeliveryStatus status, long nextAttempt, String reason);
    List<MessageDelivery> findDeadLetters(int offset, int limit);
    List<MessageDelivery> findHistory(String messageId, int offset, int limit);
    Map<DeliveryStatus, Long> countByStatus();
    List<Long> recentLatencies(int limit);
    long countCompletedSince(long since);
    long countRetriedAttempts();
    boolean requeueDeadLetter(String deliveryId);
    void deleteById(String deliveryId);
    void deleteByMessageId(String messageId);
}
