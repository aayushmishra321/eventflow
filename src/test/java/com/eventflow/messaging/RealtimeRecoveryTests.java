package com.eventflow.messaging;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.Message;
import com.eventflow.domain.observer.MessageSubject;
import com.eventflow.repository.impl.*;
import com.eventflow.service.*;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class RealtimeRecoveryTests {
    @Test
    void failedSocketSendRetriesOnTheSameConnectionAndCanBeAcknowledged() {
        var clock = mock(Clock.class);
        when(clock.millis()).thenReturn(100L);
        var topics = new TopicRepositoryImpl();
        var subscribers = new SubscriberRepositoryImpl();
        var subscriptions = new SubscriptionRepositoryImpl();
        var messages = new MessageRepositoryImpl();
        var deliveries = new MessageDeliveryRepositoryImpl();
        var subject = new MessageSubject();
        var locks = new TopicLocks();
        var retry = new RetryPolicy(2, Duration.ofMillis(10), Duration.ofSeconds(1));
        var service = new MessageService(deliveries, messages, topics, subscriptions, subject, retry, clock,
                Duration.ofSeconds(30));
        var subscriberService = new SubscriberService(subscribers, subscriptions, service, subject);
        var topic = new TopicService(topics, locks).createTopic("Recovery");
        var subscriber = subscriberService.registerSubscriber("recovery@example.com");
        var membership = new SubscriptionService(subscriptions, subscriberService, topics, locks)
                .subscribeToTopic(topic.getId(), subscriber.getId());
        var message = new Message("recover-me", topic.getId(), "Test", 0);
        new PublicationStore(messages, deliveries).save(message, List.of(membership));

        var sends = new AtomicInteger();
        subscriberService.goOnline(subscriber.getId(), "same-connection", event -> {
            if (sends.incrementAndGet() == 1) {
                throw new UncheckedIOException(new IOException("Temporary socket write failure"));
            }
        });
        var delivery = deliveries.findRealtimeDelivery(message.getId(), subscriber.getId()).orElseThrow();
        assertEquals(DeliveryStatus.RETRYING, delivery.getStatus());
        assertThrows(IllegalStateException.class, () -> service.acknowledgeMessage(message.getId(), subscriber.getId()));

        when(clock.millis()).thenReturn(delivery.getNextAttemptAt());
        try (var queue = new DispatchQueue(10, 1, SchedulingPolicy.fifo(), Duration.ofSeconds(5))) {
            var recovery = new RealtimeRecovery(deliveries, messages, subject, service, queue, clock);
            recovery.recoverDueDeliveries();
        }
        assertEquals(2, sends.get());
        assertEquals(2, delivery.getAttemptCount());
        assertEquals(DeliveryStatus.DELIVERED, delivery.getStatus());
        service.acknowledgeMessage(message.getId(), subscriber.getId());
        assertEquals(DeliveryStatus.ACKNOWLEDGED, delivery.getStatus());
    }
}
