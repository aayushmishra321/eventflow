package com.eventflow.service;

import com.eventflow.domain.Subscription;
import com.eventflow.domain.Topic;
import com.eventflow.exception.DuplicateSubscriptionException;
import com.eventflow.exception.TopicNotFoundException;
import com.eventflow.repository.SubscriptionRepository;
import com.eventflow.messaging.TopicLocks;
import com.eventflow.repository.TopicRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class SubscriptionService {
    private final SubscriptionRepository subscriptions;
    private final SubscriberService subscribers;
    private final TopicRepository topics;
    private final TopicLocks locks;

    public SubscriptionService(SubscriptionRepository subscriptions, SubscriberService subscribers, TopicRepository topics, TopicLocks locks) {
        this.subscriptions = subscriptions;
        this.subscribers = subscribers;
        this.topics = topics;
        this.locks = locks;
    }

    public Subscription subscribeToTopic(String topicId, String subscriberId) {
        return subscribeToTopic(topicId, subscriberId, null, null, false);
    }

    public Subscription subscribeToTopic(String topicId, String subscriberId, String consumerGroup, String filterContains,
            boolean webhook) {
        return locks.within(topicId, () -> {
            Topic topic = requireTopic(topicId);
            subscribers.getSubscriber(subscriberId);
            if (!topic.isActive()) {
                throw new IllegalStateException("Topic is inactive: " + topicId);
            }
            if (subscriptions.findByTopic(topicId).stream().anyMatch(s -> s.getSubscriberId().equals(subscriberId))) {
                throw new DuplicateSubscriptionException(topicId, subscriberId);
            }

            var subscription = new Subscription(UUID.randomUUID().toString(), topicId, subscriberId, true,
                    System.currentTimeMillis());
            subscription.setConsumerGroup(consumerGroup);
            subscription.setFilterContains(filterContains);
            subscription.setWebhook(webhook);
            return subscriptions.save(subscription);
        });
    }

    public void unsubscribeFromTopic(String topicId, String subscriberId) {
        locks.runWithin(topicId, () -> {
            requireTopic(topicId);
            subscribers.getSubscriber(subscriberId);
            subscriptions.deactivateSubscription(topicId, subscriberId);
        });
    }

    private Topic requireTopic(String topicId) {
        return topics.findById(topicId).orElseThrow(() -> new TopicNotFoundException(topicId));
    }
}
