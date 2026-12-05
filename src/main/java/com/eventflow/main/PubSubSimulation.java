package com.eventflow.main;

import com.eventflow.domain.Message;
import com.eventflow.domain.observer.MessageSubject;
import com.eventflow.messaging.DispatchQueue;
import com.eventflow.messaging.SchedulingPolicy;
import com.eventflow.messaging.TopicLocks;
import com.eventflow.repository.impl.*;
import com.eventflow.service.*;
import java.time.Clock;
import java.time.Duration;

public class PubSubSimulation {
    public static void main(String[] args) {
        var topics = new TopicRepositoryImpl();
        var subscribers = new SubscriberRepositoryImpl();
        var messages = new MessageRepositoryImpl();
        var subscriptions = new SubscriptionRepositoryImpl();
        var deliveries = new MessageDeliveryRepositoryImpl();

        var subject = new MessageSubject();
        var locks = new TopicLocks();
        var retryPolicy = new RetryPolicy(3, Duration.ofSeconds(1), Duration.ofMinutes(1));
        var messageService = new MessageService(deliveries, messages, topics, subscriptions, subject,
                retryPolicy, Clock.systemUTC(), Duration.ofMinutes(2));
        var topicService = new TopicService(topics, locks);
        var subscriberService = new SubscriberService(subscribers, subscriptions, messageService, subject);
        var subscriptionService = new SubscriptionService(subscriptions, subscriberService, topics, locks);

        var topic = topicService.createTopic("Technology");
        var alice = subscriberService.registerSubscriber("alice@example.com");
        subscriptionService.subscribeToTopic(topic.getId(), alice.getId());

        Message message;
        try (var queue = new DispatchQueue(16, 1, SchedulingPolicy.fifo(), Duration.ofSeconds(5))) {
            var email = new EmailDeliveryWorker(deliveries, messages, subscribers,
                    (recipient, published) -> System.out.println("Email to " + recipient + ": " + published.getContent()),
                    Runnable::run, retryPolicy,
                    Clock.systemUTC(), Duration.ofMinutes(2));
            var publisher = new PublisherService(topics, subscriptions,
                    new PublicationStore(messages, deliveries), java.util.List.of(messageService, email), queue, locks);
            message = publisher.publishMessage(topic.getId(), "Published while Alice was offline");
        }

        subscriberService.goOnline(alice.getId(), "demo",
                received -> System.out.println("WebSocket delivery: " + received.getContent()));
        messageService.acknowledgeMessage(message.getId(), alice.getId());
        System.out.println("Delivery status: "
                + deliveries.findRealtimeDelivery(message.getId(), alice.getId()).orElseThrow().getStatus());
    }
}
