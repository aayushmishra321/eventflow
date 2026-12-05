package com.eventflow.repository.impl;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.repository.MessageDeliveryRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

@Repository
public class MessageDeliveryRepositoryImpl implements MessageDeliveryRepository {
    private final Map<String, MessageDelivery> deliveries = new ConcurrentHashMap<>();

    @Override
    public MessageDelivery save(MessageDelivery delivery) {
        deliveries.put(delivery.getId(), delivery);
        return delivery;
    }

    @Override
    public Optional<MessageDelivery> findRealtimeDelivery(String messageId, String subscriberId) {
        return deliveries.values().stream()
                .filter(delivery -> delivery.getChannel() == DeliveryChannel.REALTIME
                        && delivery.getMessageId().equals(messageId)
                        && delivery.getSubscriberId().equals(subscriberId))
                .findFirst();
    }

    @Override
    public List<MessageDelivery> findPendingBySubscriber(String subscriberId) {
        return findUnacknowledgedBySubscriber(subscriberId).stream()
                .filter(delivery -> delivery.getStatus() == DeliveryStatus.PENDING)
                .toList();
    }

    @Override
    public List<MessageDelivery> findUnacknowledgedBySubscriber(String subscriberId) {
        return deliveries.values().stream()
                .filter(delivery -> delivery.getChannel() == DeliveryChannel.REALTIME
                        && delivery.getSubscriberId().equals(subscriberId)
                        && delivery.getStatus() != DeliveryStatus.ACKNOWLEDGED)
                .sorted(Comparator.comparingLong(MessageDelivery::getCreatedAt).thenComparing(MessageDelivery::getId))
                .toList();
    }

    @Override
    public void updateDeliveryStatus(String deliveryId, DeliveryStatus status) {
        deliveries.computeIfPresent(deliveryId, (id, delivery) -> {
            if (delivery.getStatus().ordinal() < status.ordinal()) {
                if (status == DeliveryStatus.ACKNOWLEDGED) {
                    delivery.setAcknowledgedAt(System.currentTimeMillis());
                }
                delivery.setStatus(status);
            }
            return delivery;
        });
    }

    @Override
    public void deleteById(String deliveryId) {
        deliveries.remove(deliveryId);
    }
}
