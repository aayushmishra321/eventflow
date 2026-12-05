package com.eventflow.repository.impl;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.repository.MessageDeliveryRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Profile("!postgres")
@Repository
public class MessageDeliveryRepositoryImpl implements MessageDeliveryRepository {
    private final Map<String, MessageDelivery> deliveries = new ConcurrentHashMap<>();
    private final Map<RealtimeKey, MessageDelivery> realtime = new ConcurrentHashMap<>();

    @Override
    public MessageDelivery save(MessageDelivery delivery) {
        if (delivery.getChannel() == DeliveryChannel.REALTIME) {
            realtime.compute(key(delivery), (key, existing) -> {
                if (existing != null && !existing.getId().equals(delivery.getId())) {
                    throw new org.springframework.dao.DuplicateKeyException("Realtime delivery already exists");
                }
                return delivery;
            });
        }
        deliveries.put(delivery.getId(), delivery);
        return delivery;
    }

    @Override
    public Optional<MessageDelivery> findRealtimeDelivery(String messageId, String subscriberId) {
        return Optional.ofNullable(realtime.get(new RealtimeKey(messageId, subscriberId)));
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
    public List<MessageDelivery> findUnacknowledgedBySubscription(String subscriptionId) {
        return deliveries.values().stream()
                .filter(delivery -> subscriptionId.equals(delivery.getSubscriptionId())
                        && delivery.getChannel() == DeliveryChannel.REALTIME
                        && delivery.getStatus() != DeliveryStatus.ACKNOWLEDGED)
                .sorted(Comparator.comparingLong(MessageDelivery::getCreatedAt).thenComparing(MessageDelivery::getId))
                .toList();
    }

    @Override
    public void updateDeliveryStatus(String deliveryId, DeliveryStatus status) {
        deliveries.computeIfPresent(deliveryId, (id, delivery) -> {
            if ((delivery.getStatus() == DeliveryStatus.PENDING && status == DeliveryStatus.DELIVERED)
                    || (delivery.getStatus() == DeliveryStatus.DELIVERED && status == DeliveryStatus.ACKNOWLEDGED)) {
                if (status == DeliveryStatus.ACKNOWLEDGED) {
                    delivery.setAcknowledgedAt(System.currentTimeMillis());
                }
                delivery.setStatus(status);
            }
            return delivery;
        });
    }

    @Override
    public List<String> findDueOutboundIds(DeliveryChannel channel, long now, int limit) {
        return deliveries.values().stream().filter(delivery -> delivery.canClaim(channel, now))
                .sorted(Comparator.comparingLong(MessageDelivery::getNextAttemptAt).thenComparing(MessageDelivery::getId))
                .limit(limit).map(MessageDelivery::getId).toList();
    }

    @Override
    public Optional<MessageDelivery.DeliveryAttempt> claim(String deliveryId, DeliveryChannel channel, long now,
            long leaseUntil, int maxAttempts) {
        var result = new AtomicReference<MessageDelivery.DeliveryAttempt>();
        deliveries.computeIfPresent(deliveryId, (id, delivery) -> {
            result.set(delivery.claim(channel, now, leaseUntil, maxAttempts, UUID.randomUUID().toString()));
            return delivery;
        });
        return Optional.ofNullable(result.get());
    }

    @Override
    public List<MessageDelivery> findDueRealtime(List<String> subscribers, long now, int limit) {
        var online = java.util.Set.copyOf(subscribers);
        return deliveries.values().stream()
                .filter(delivery -> online.contains(delivery.getSubscriberId())
                        && delivery.canClaim(DeliveryChannel.REALTIME, now))
                .sorted(Comparator.comparingLong(MessageDelivery::getNextAttemptAt).thenComparing(MessageDelivery::getId))
                .limit(limit).toList();
    }

    @Override
    public void finishAttempt(MessageDelivery.DeliveryAttempt attempt, DeliveryStatus status, long nextAttempt, String reason) {
        deliveries.computeIfPresent(attempt.deliveryId(), (id, delivery) -> {
            if (attempt.token().equals(delivery.getLeaseToken())) {
                delivery.finishAttempt(status, nextAttempt, reason);
            }
            return delivery;
        });
    }

    @Override
    public List<MessageDelivery> findDeadLetters(int offset, int limit) {
        return deliveries.values().stream().filter(delivery -> delivery.getStatus() == DeliveryStatus.DEAD_LETTER)
                .sorted(Comparator.comparingLong(MessageDelivery::getCreatedAt).thenComparing(MessageDelivery::getId))
                .skip(offset).limit(limit).toList();
    }

    @Override
    public List<MessageDelivery> findHistory(String messageId, int offset, int limit) {
        return deliveries.values().stream().filter(delivery -> messageId == null || messageId.equals(delivery.getMessageId()))
                .sorted(Comparator.comparingLong(MessageDelivery::getCreatedAt).reversed().thenComparing(MessageDelivery::getId))
                .skip(offset).limit(limit).toList();
    }

    @Override
    public Map<DeliveryStatus, Long> countByStatus() {
        return deliveries.values().stream().collect(java.util.stream.Collectors.groupingBy(
                MessageDelivery::getStatus, java.util.stream.Collectors.counting()));
    }

    @Override
    public List<Long> recentLatencies(int limit) {
        return deliveries.values().stream().filter(delivery -> delivery.getCompletedAt() != null)
                .sorted(Comparator.comparing(MessageDelivery::getCompletedAt).reversed()).limit(limit)
                .map(delivery -> Math.max(0, delivery.getCompletedAt() - delivery.getCreatedAt())).toList();
    }

    @Override
    public long countCompletedSince(long since) {
        return deliveries.values().stream().filter(delivery -> {
            Long completed = delivery.getCompletedAt();
            return completed != null && completed >= since;
        }).count();
    }

    @Override
    public long countRetriedAttempts() {
        return deliveries.values().stream().mapToLong(delivery -> Math.max(0, delivery.getAttemptCount() - 1)).sum();
    }

    @Override
    public boolean requeueDeadLetter(String deliveryId) {
        var changed = new java.util.concurrent.atomic.AtomicBoolean();
        deliveries.computeIfPresent(deliveryId, (id, delivery) -> {
            changed.set(delivery.requeueDeadLetter());
            return delivery;
        });
        return changed.get();
    }

    @Override
    public void deleteById(String deliveryId) {
        var delivery = deliveries.remove(deliveryId);
        if (delivery != null && delivery.getChannel() == DeliveryChannel.REALTIME) {
            realtime.remove(key(delivery), delivery);
        }
    }

    @Override
    public void deleteByMessageId(String messageId) {
        deliveries.values().stream().filter(delivery -> messageId.equals(delivery.getMessageId()))
                .map(MessageDelivery::getId).toList().forEach(this::deleteById);
    }

    private RealtimeKey key(MessageDelivery delivery) {
        return new RealtimeKey(delivery.getMessageId(), delivery.getSubscriberId());
    }

    private record RealtimeKey(String messageId, String subscriberId) {}
}
