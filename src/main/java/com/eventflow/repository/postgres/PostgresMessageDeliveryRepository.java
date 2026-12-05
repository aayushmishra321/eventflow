package com.eventflow.repository.postgres;

import com.eventflow.domain.MessageDelivery;
import com.eventflow.repository.MessageDeliveryRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.DeliveryStatus;
import java.util.List;
import java.util.Map;
import java.util.EnumMap;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("postgres")
@Transactional(readOnly = true)
public class PostgresMessageDeliveryRepository implements MessageDeliveryRepository {
    @PersistenceContext
    private EntityManager entities;

    @Override
    @Transactional
    public MessageDelivery save(MessageDelivery value) {
        return entities.merge(value);
    }

    @Override
    public Optional<MessageDelivery> findRealtimeDelivery(String messageId, String subscriberId) {
        return entities.createQuery("""
                select d from MessageDelivery d
                where d.messageId = :message and d.subscriberId = :subscriber and d.channel = :channel
                """, MessageDelivery.class).setParameter("message", messageId)
                .setParameter("subscriber", subscriberId).setParameter("channel", DeliveryChannel.REALTIME)
                .setMaxResults(1).getResultList().stream().findFirst();
    }

    @Override
    public List<MessageDelivery> findPendingBySubscriber(String id) {
        return entities.createQuery("""
                select d from MessageDelivery d
                where d.subscriberId = :id and d.channel = :channel and d.status = :status order by d.createdAt, d.id
                """, MessageDelivery.class).setParameter("id", id)
                .setParameter("channel", DeliveryChannel.REALTIME)
                .setParameter("status", DeliveryStatus.PENDING).getResultList();
    }

    @Override
    public List<MessageDelivery> findUnacknowledgedBySubscriber(String id) {
        return entities.createQuery("""
                select d from MessageDelivery d
                where d.subscriberId = :id and d.channel = :channel and d.status <> :ack order by d.createdAt, d.id
                """, MessageDelivery.class).setParameter("id", id)
                .setParameter("channel", DeliveryChannel.REALTIME)
                .setParameter("ack", DeliveryStatus.ACKNOWLEDGED).getResultList();
    }

    @Override
    public List<MessageDelivery> findUnacknowledgedBySubscription(String id) {
        return entities.createQuery("""
                select d from MessageDelivery d
                where d.subscriptionId = :id and d.channel = :channel and d.status <> :ack order by d.createdAt, d.id
                """, MessageDelivery.class).setParameter("id", id)
                .setParameter("channel", DeliveryChannel.REALTIME)
                .setParameter("ack", DeliveryStatus.ACKNOWLEDGED).getResultList();
    }

    @Override
    @Transactional
    public void updateDeliveryStatus(String id, DeliveryStatus status) {
        switch (status) {
            case DELIVERED -> entities.createQuery("""
                    update MessageDelivery d set d.status = :delivered
                    where d.id = :id and d.status = :pending
                    """).setParameter("id", id).setParameter("delivered", status)
                    .setParameter("pending", DeliveryStatus.PENDING).executeUpdate();
            case ACKNOWLEDGED -> entities.createQuery("""
                    update MessageDelivery d set d.status = :ack, d.acknowledgedAt = :now
                    where d.id = :id and d.status = :delivered
                    """).setParameter("id", id).setParameter("ack", status)
                    .setParameter("now", System.currentTimeMillis())
                    .setParameter("delivered", DeliveryStatus.DELIVERED).executeUpdate();
            case PENDING, PROCESSING, RETRYING, DEAD_LETTER -> { }
        }
    }

    @Override
    public List<String> findDueOutboundIds(DeliveryChannel channel, long now, int limit) {
        return entities.createQuery("""
                select d.id from MessageDelivery d
                where d.channel = :channel and d.status in :eligible and d.nextAttemptAt <= :now
                order by d.nextAttemptAt, d.id
                """, String.class).setParameter("channel", channel)
                .setParameter("eligible", List.of(DeliveryStatus.PENDING, DeliveryStatus.RETRYING, DeliveryStatus.PROCESSING))
                .setParameter("now", now).setMaxResults(limit).getResultList();
    }

    @Override
    @Transactional
    public Optional<MessageDelivery.DeliveryAttempt> claim(String id, DeliveryChannel channel, long now, long leaseUntil,
            int maxAttempts) {
        var delivery = entities.find(MessageDelivery.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (delivery == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(delivery.claim(channel, now, leaseUntil, maxAttempts, UUID.randomUUID().toString()));
    }

    @Override
    public List<MessageDelivery> findDueRealtime(List<String> subscribers, long now, int limit) {
        if (subscribers.isEmpty()) {
            return List.of();
        }
        return entities.createQuery("""
                select d from MessageDelivery d where d.channel = :realtime and d.status in :eligible
                and d.nextAttemptAt <= :now and d.subscriberId in :online order by d.nextAttemptAt, d.id
                """, MessageDelivery.class).setParameter("realtime", DeliveryChannel.REALTIME)
                .setParameter("eligible", List.of(DeliveryStatus.PENDING, DeliveryStatus.RETRYING, DeliveryStatus.PROCESSING))
                .setParameter("now", now).setParameter("online", subscribers).setMaxResults(limit).getResultList();
    }

    @Override
    @Transactional
    public void finishAttempt(MessageDelivery.DeliveryAttempt attempt, DeliveryStatus status, long nextAttempt, String reason) {
        var delivery = entities.find(MessageDelivery.class, attempt.deliveryId(), LockModeType.PESSIMISTIC_WRITE);
        if (delivery != null && attempt.token().equals(delivery.getLeaseToken())) {
            delivery.finishAttempt(status, nextAttempt, reason);
        }
    }

    @Override
    public List<MessageDelivery> findDeadLetters(int offset, int limit) {
        return entities.createQuery("""
                select d from MessageDelivery d where d.status = :dead order by d.createdAt, d.id
                """, MessageDelivery.class).setParameter("dead", DeliveryStatus.DEAD_LETTER)
                .setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    @Override
    public List<MessageDelivery> findHistory(String messageId, int offset, int limit) {
        String statement = "select d from MessageDelivery d"
                + (messageId == null ? "" : " where d.messageId = :message")
                + " order by d.createdAt desc, d.id";
        var query = entities.createQuery(statement, MessageDelivery.class);
        if (messageId != null) {
            query.setParameter("message", messageId);
        }
        return query.setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    @Override
    public Map<DeliveryStatus, Long> countByStatus() {
        var totals = new EnumMap<DeliveryStatus, Long>(DeliveryStatus.class);
        entities.createQuery("select d.status, count(d) from MessageDelivery d group by d.status", Object[].class)
                .getResultList().forEach(row -> totals.put((DeliveryStatus) row[0], (Long) row[1]));
        return totals;
    }

    @Override
    public List<Long> recentLatencies(int limit) {
        return entities.createQuery("""
                select d.completedAt - d.createdAt from MessageDelivery d
                where d.completedAt is not null order by d.completedAt desc
                """, Long.class).setMaxResults(limit).getResultList();
    }

    @Override
    public long countCompletedSince(long since) {
        return entities.createQuery("select count(d) from MessageDelivery d where d.completedAt >= :since", Long.class)
                .setParameter("since", since).getSingleResult();
    }

    @Override
    public long countRetriedAttempts() {
        return entities.createQuery("""
                select coalesce(sum(d.attemptCount - 1), 0) from MessageDelivery d where d.attemptCount > 1
                """, Long.class).getSingleResult();
    }

    @Override
    @Transactional
    public boolean requeueDeadLetter(String id) {
        var delivery = entities.find(MessageDelivery.class, id, LockModeType.PESSIMISTIC_WRITE);
        return delivery != null && delivery.requeueDeadLetter();
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        MessageDelivery value = entities.find(MessageDelivery.class, id);
        if (value != null) {
            entities.remove(value);
        }
    }

    @Override
    @Transactional
    public void deleteByMessageId(String messageId) {
        entities.createQuery("delete from MessageDelivery d where d.messageId = :id")
                .setParameter("id", messageId).executeUpdate();
    }
}
