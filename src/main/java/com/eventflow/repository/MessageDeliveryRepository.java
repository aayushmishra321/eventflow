package com.eventflow.repository;

import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.MessageDelivery;
import java.util.List;
import java.util.Optional;

public interface MessageDeliveryRepository {
    MessageDelivery save(MessageDelivery delivery);
    Optional<MessageDelivery> findRealtimeDelivery(String messageId, String subscriberId);
    List<MessageDelivery> findPendingBySubscriber(String subscriberId);
    List<MessageDelivery> findUnacknowledgedBySubscriber(String subscriberId);
    void updateDeliveryStatus(String deliveryId, DeliveryStatus status);
    void deleteById(String deliveryId);
}
