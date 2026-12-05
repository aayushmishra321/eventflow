package com.eventflow.main;

import com.eventflow.repository.impl.*;
import com.eventflow.service.*;

public class PubSubSimulation {
    public static void main(String[] args) {
        var topics = new TopicRepositoryImpl();
        var subscribers = new SubscriberRepositoryImpl();
        var messages = new MessageRepositoryImpl();
        var subscriptions = new SubscriptionRepositoryImpl();
        var deliveries = new MessageDeliveryRepositoryImpl();

        var messageService = new MessageService(deliveries, messages, topics);
        var topicService = new TopicService(topics);
        var subscriberService = new SubscriberService(subscribers, subscriptions, topics, messageService);
        var subscriptionService = new SubscriptionService(subscriptions, subscribers, topics,
                (email, message) -> System.out.println("Email to " + email + ": " + message.getContent()));
        var publisher = new PublisherService(topics, messages, subscriptions, messageService);

        var topic = topicService.createTopic("Technology");
        var alice = subscriberService.registerSubscriber("alice@example.com");
        subscriptionService.subscribeToTopic(topic.getId(), alice.getId());

        var message = publisher.publishMessage(topic.getId(), "Published while Alice was offline");
        subscriberService.goOnline(alice.getId(), "demo",
                received -> System.out.println("WebSocket delivery: " + received.getContent()));
        messageService.acknowledgeMessage(message.getId(), alice.getId());
        System.out.println("Delivery status: "
                + deliveries.findRealtimeDelivery(message.getId(), alice.getId()).orElseThrow().getStatus());
    }
}
