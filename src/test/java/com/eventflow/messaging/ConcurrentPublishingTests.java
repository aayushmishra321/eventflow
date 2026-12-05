package com.eventflow.messaging;

import static org.junit.jupiter.api.Assertions.*;

import com.eventflow.domain.observer.MessageSubject;
import com.eventflow.exception.DuplicateSubscriptionException;
import com.eventflow.repository.impl.*;
import com.eventflow.service.*;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ConcurrentPublishingTests {
    @Test
    void slowDeliveryLeavesAnotherTopicAvailable() throws Exception {
        var seen = new CountDownLatch(1);
        var blocked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var fixture = new Fixture(); var caller = Executors.newSingleThreadExecutor()) {
            try {
                fixture.subscribe("slow", message -> {
                    blocked.countDown();
                    try {
                        release.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
                fixture.subscribe("fast", message -> seen.countDown());
                fixture.publisher.publishMessage(fixture.slowId, "Block one worker");
                assertTrue(blocked.await(5, TimeUnit.SECONDS));
                caller.submit(() -> fixture.publisher.publishMessage(fixture.fastId, "Deliver on another worker"))
                        .get(5, TimeUnit.SECONDS);
                assertTrue(seen.await(3, TimeUnit.SECONDS));
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void oneActiveSubscriptionIsCreatedUnderContention() throws Exception {
        try (var fixture = new Fixture(); var callers = Executors.newFixedThreadPool(4)) {
            var subscriber = fixture.subscriberService.registerSubscriber("race@example.com");
            var work = new ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int index = 0; index < 12; index++) {
                work.add(callers.submit(() -> {
                    try {
                        fixture.subscriptionService.subscribeToTopic(fixture.fastId, subscriber.getId());
                        return true;
                    } catch (DuplicateSubscriptionException e) {
                        return false;
                    }
                }));
            }
            int accepted = 0;
            for (var result : work) {
                if (result.get(5, TimeUnit.SECONDS)) {
                    accepted++;
                }
            }
            assertEquals(1, accepted);
            assertEquals(1, fixture.subscriptions.findByTopic(fixture.fastId).size());
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final DispatchQueue queue = new DispatchQueue(32, 2, SchedulingPolicy.fifo(), Duration.ofSeconds(10));
        private final SubscriptionRepositoryImpl subscriptions = new SubscriptionRepositoryImpl();
        private final SubscriberService subscriberService;
        private final SubscriptionService subscriptionService;
        private final PublisherService publisher;
        private final String slowId;
        private final String fastId;

        Fixture() {
            var topics = new TopicRepositoryImpl();
            var subscribers = new SubscriberRepositoryImpl();
            var messages = new MessageRepositoryImpl();
            var deliveries = new MessageDeliveryRepositoryImpl();
            var subject = new MessageSubject();
            var locks = new TopicLocks();
            var retryPolicy = new RetryPolicy(3, Duration.ofSeconds(1), Duration.ofMinutes(1));
            var messageService = new MessageService(deliveries, messages, topics, subscriptions, subject,
                    retryPolicy, Clock.systemUTC(), Duration.ofMinutes(2));
            var topicService = new TopicService(topics, locks);
            subscriberService = new SubscriberService(subscribers, subscriptions, messageService, subject);
            subscriptionService = new SubscriptionService(subscriptions, subscriberService, topics, locks);
            var emailWorker = new EmailDeliveryWorker(deliveries, messages, subscribers,
                    (email, message) -> {}, Runnable::run,
                    retryPolicy,
                    Clock.systemUTC(), Duration.ofMinutes(2));
            publisher = new PublisherService(topics, subscriptions,
                    new PublicationStore(messages, deliveries), java.util.List.of(messageService, emailWorker), queue, locks);
            slowId = topicService.createTopic("slow").getId();
            fastId = topicService.createTopic("fast").getId();
        }

        void subscribe(String name, java.util.function.Consumer<com.eventflow.domain.Message> transport) {
            var subscriber = subscriberService.registerSubscriber(name + "@example.com");
            subscriptionService.subscribeToTopic(name.equals("slow") ? slowId : fastId, subscriber.getId());
            subscriberService.goOnline(subscriber.getId(), name, transport);
        }

        @Override
        public void close() {
            queue.close();
        }
    }
}
