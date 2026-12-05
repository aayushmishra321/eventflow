package com.eventflow.service;

import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.Message;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.domain.Subscription;
import com.eventflow.domain.observer.MessageSubject;
import com.eventflow.domain.observer.RealtimeSubscriber;
import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import com.eventflow.repository.SubscriptionRepository;
import com.eventflow.repository.TopicRepository;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class MessageService implements DeliveryWorker {
    private static final Logger LOG = LoggerFactory.getLogger(MessageService.class);
    private final MessageDeliveryRepository deliveries;
    private final MessageRepository messages;
    private final TopicRepository topics;
    private final SubscriptionRepository subscriptions;
    private final MessageSubject subject;
    private final RetryPolicy retryPolicy;
    private final Clock clock;
    private final long leaseMillis;
    private final Map<String, Attempt> inFlight = new ConcurrentHashMap<>();

    public MessageService(MessageDeliveryRepository deliveries, MessageRepository messages, TopicRepository topics,
            SubscriptionRepository subscriptions, MessageSubject subject,
            @Qualifier("realtimeRetryPolicy") RetryPolicy retryPolicy, Clock clock,
            @Value("${eventflow.realtime.lease:2m}") Duration lease) {
        if (lease.toMillis() < 1) {
            throw new IllegalArgumentException("Realtime lease must be positive");
        }
        this.deliveries = deliveries;
        this.messages = messages;
        this.topics = topics;
        this.subscriptions = subscriptions;
        this.subject = subject;
        this.retryPolicy = retryPolicy;
        this.clock = clock;
        this.leaseMillis = lease.toMillis();
    }

    public void acknowledgeMessage(String messageId, String subscriberId) {
        messages.findById(messageId).filter(message -> !message.isExpired(clock.millis()))
                .orElseThrow(() -> new NoSuchElementException("Message not found"));
        MessageDelivery delivery = findDelivery(messageId, subscriberId);
        if (!canAcknowledge(delivery)) {
            Attempt attempt = inFlight.get(delivery.getId());
            if (attempt != null) {
                awaitAttempt(attempt);
            }
            if (!canAcknowledge(findDelivery(messageId, subscriberId))) {
                throw new IllegalStateException("Message has not been delivered yet");
            }
        }
        deliveries.updateDeliveryStatus(delivery.getId(), DeliveryStatus.ACKNOWLEDGED);
    }

    private boolean canAcknowledge(MessageDelivery delivery) {
        return delivery.getStatus() == DeliveryStatus.DELIVERED || delivery.getStatus() == DeliveryStatus.ACKNOWLEDGED;
    }

    private MessageDelivery findDelivery(String messageId, String subscriberId) {
        return deliveries.findRealtimeDelivery(messageId, subscriberId)
                .orElseThrow(() -> new NoSuchElementException("Delivery not found"));
    }

    private void awaitAttempt(Attempt attempt) {
        try {
            attempt.completed().get(5, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Delivery attempt was interrupted", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException("The delivery attempt has not completed", exception);
        }
    }

    void replay(Subscription subscription, RealtimeSubscriber connection) {
        for (MessageDelivery delivery : deliveries.findUnacknowledgedBySubscription(subscription.getId())) {
            messages.findById(delivery.getMessageId())
                    .ifPresent(message -> send(message, delivery, connection, true));
        }
    }

    void sendRealtime(Message message, MessageDelivery delivery) {
        RealtimeSubscriber connection = subject.connection(delivery.getSubscriberId());
        if (connection != null) {
            send(message, delivery, connection, false);
        }
    }

    @Override
    public DeliveryChannel channel() {
        return DeliveryChannel.REALTIME;
    }

    @Override
    public void dispatch(Message message, MessageDelivery delivery) {
        sendRealtime(message, delivery);
    }

    private void send(Message message, MessageDelivery delivery, RealtimeSubscriber connection, boolean replay) {
        var attempt = new Attempt(connection, new CompletableFuture<>());
        Attempt earlier = inFlight.putIfAbsent(delivery.getId(), attempt);
        if (earlier != null) {
            if (replay && earlier.connection() != connection) {
                earlier.completed().thenRun(() -> send(message, delivery, connection, true));
            }
            return;
        }

        try {
            DeliveryStatus status = findDelivery(message.getId(), delivery.getSubscriberId()).getStatus();
            if (status == DeliveryStatus.ACKNOWLEDGED || status == DeliveryStatus.DEAD_LETTER
                    || subject.connection(delivery.getSubscriberId()) != connection) {
                return;
            }
            if (status == DeliveryStatus.DELIVERED) {
                if (replay && eligible(message, delivery)) {
                    replayDelivered(message, delivery, connection);
                }
            } else {
                long now = clock.millis();
                deliveries.claim(delivery.getId(), DeliveryChannel.REALTIME, now, now + leaseMillis, retryPolicy.maxAttempts())
                        .ifPresent(claim -> sendClaimed(message, delivery, connection, claim));
            }
        } finally {
            inFlight.remove(delivery.getId(), attempt);
            attempt.completed().complete(null);
        }
    }

    private void replayDelivered(Message message, MessageDelivery delivery, RealtimeSubscriber connection) {
        try {
            connection.update(message);
        } catch (UncheckedIOException | IllegalStateException exception) {
            LOG.debug("Replay failed for delivery {}", delivery.getId(), exception);
        }
    }

    private void sendClaimed(Message message, MessageDelivery delivery, RealtimeSubscriber connection,
            MessageDelivery.DeliveryAttempt claim) {
        if (!eligible(message, delivery)) {
            deliveries.finishAttempt(claim, DeliveryStatus.DEAD_LETTER, 0, "Topic or subscription is inactive");
            return;
        }
        try {
            connection.update(message);
        } catch (UncheckedIOException | IllegalStateException exception) {
            String reason = exception.getClass().getSimpleName();
            if (claim.number() >= retryPolicy.maxAttempts()) {
                deliveries.finishAttempt(claim, DeliveryStatus.DEAD_LETTER, 0, reason);
            } else {
                deliveries.finishAttempt(claim, DeliveryStatus.RETRYING,
                        clock.millis() + retryPolicy.delayMillis(claim.number()), reason);
            }
            return;
        }
        deliveries.finishAttempt(claim, DeliveryStatus.DELIVERED, 0, null);
    }

    private boolean eligible(Message message, MessageDelivery delivery) {
        return !message.isExpired(clock.millis())
                && topics.findById(message.getTopicId()).map(topic -> topic.isActive()).orElse(false)
                && subscriptions.isActive(delivery.getSubscriptionId());
    }

    private record Attempt(RealtimeSubscriber connection, CompletableFuture<Void> completed) {}
}
