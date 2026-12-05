package com.eventflow.service;

import com.eventflow.domain.Message;
import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.domain.Priority;
import com.eventflow.domain.Topic;
import com.eventflow.exception.TopicNotFoundException;
import com.eventflow.messaging.DispatchQueue;
import com.eventflow.messaging.RecipientSelector;
import com.eventflow.messaging.TopicLocks;
import com.eventflow.repository.SubscriptionRepository;
import com.eventflow.repository.TopicRepository;
import java.util.List;
import java.util.UUID;
import java.util.Objects;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class PublisherService {
    private static final Logger LOG = LoggerFactory.getLogger(PublisherService.class);
    private final TopicRepository topics;
    private final SubscriptionRepository subscriptions;
    private final PublicationStore publicationStore;
    private final Map<DeliveryChannel, DeliveryWorker> workers;
    private final DispatchQueue queue;
    private final TopicLocks locks;

    public PublisherService(TopicRepository topics, SubscriptionRepository subscriptions,
            PublicationStore publicationStore, List<DeliveryWorker> workers,
            DispatchQueue queue, TopicLocks locks) {
        this.topics = topics;
        this.subscriptions = subscriptions;
        this.publicationStore = publicationStore;
        this.workers = workers.stream().collect(Collectors.toUnmodifiableMap(DeliveryWorker::channel, Function.identity()));
        this.queue = queue;
        this.locks = locks;
    }

    public Message publishMessage(String topicId, String content) {
        return publishMessage(topicId, content, Priority.MEDIUM);
    }

    public Message publishMessage(String topicId, String content, Priority priority) {
        return publishMessage(topicId, content, priority, null);
    }

    public Message publishMessage(String topicId, String content, Priority priority, String idempotencyKey) {
        return publishMessage(topicId, content, priority, idempotencyKey, null, null);
    }

    public Message publishMessage(String topicId, String content, Priority priority, String idempotencyKey,
            Long ttlSeconds, String correlationId) {
        Priority requestedPriority = priority == null ? Priority.MEDIUM : priority;
        return locks.within(topicId, () -> {
            if (idempotencyKey != null) {
                var previous = publicationStore.findByIdempotencyKey(topicId, idempotencyKey);
                if (previous.isPresent()) {
                    return validateRetry(previous.get(), content, requestedPriority, ttlSeconds, correlationId);
                }
            }
            Topic topic = topics.findById(topicId).orElseThrow(() -> new TopicNotFoundException(topicId));
            if (!topic.isActive()) {
                throw new IllegalStateException("Topic is inactive: " + topicId);
            }

            Message message = new Message(UUID.randomUUID().toString(), topicId, content, System.currentTimeMillis());
            message.setPriority(requestedPriority);
            message.setIdempotencyKey(idempotencyKey);
            message.setTtlSeconds(ttlSeconds);
            message.setCorrelationId(correlationId == null ? message.getId() : correlationId);
            Long expiration = shortest(ttlSeconds, topic.getRetentionSeconds());
            if (expiration != null) {
                message.setExpiresAt(message.getTimestamp() + expiration * 1000);
            }
            queue.submit(requestedPriority, () -> {
                List<MessageDelivery> pending = publicationStore.save(message,
                        RecipientSelector.select(message, subscriptions.findByTopic(topicId)));
                return () -> dispatch(message, pending);
            });
            LOG.atDebug().addKeyValue("messageId", message.getId())
                    .addKeyValue("topicId", topicId).addKeyValue("correlationId", message.getCorrelationId())
                    .log("Publication accepted");
            return message;
        });
    }

    private Message validateRetry(Message previous, String content, Priority priority, Long ttl, String correlationId) {
        if (!previous.getContent().equals(content) || previous.getPriority() != priority
                || !Objects.equals(previous.getTtlSeconds(), ttl)
                || (correlationId != null && !correlationId.equals(previous.getCorrelationId()))) {
            throw new IllegalStateException("Idempotency-Key already used for a different publication");
        }
        return previous;
    }

    private Long shortest(Long requested, Long retention) {
        if (requested == null) {
            return retention;
        }
        return retention == null ? requested : Math.min(requested, retention);
    }

    private void dispatch(Message message, List<MessageDelivery> pending) {
        for (MessageDelivery delivery : pending) {
            var worker = workers.get(delivery.getChannel());
            if (worker != null) {
                worker.dispatch(message, delivery);
            }
        }
    }
}
