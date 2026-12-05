package com.eventflow.service;

import com.eventflow.domain.Message;
import com.eventflow.domain.Subscriber;
import com.eventflow.domain.Subscription;
import com.eventflow.domain.Topic;
import com.eventflow.domain.observer.EmailSubscriber;
import com.eventflow.exception.DuplicateSubscriptionException;
import com.eventflow.exception.SubscriberNotFoundException;
import com.eventflow.exception.TopicNotFoundException;
import com.eventflow.repository.SubscriberRepository;
import com.eventflow.repository.SubscriptionRepository;
import com.eventflow.repository.TopicRepository;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Service;

@Service
public class SubscriptionService {
    private final SubscriptionRepository subscriptions;
    private final SubscriberRepository subscribers;
    private final TopicRepository topics;
    private final BiConsumer<String, Message> emailSender;

    public SubscriptionService(SubscriptionRepository subscriptions, SubscriberRepository subscribers,
            TopicRepository topics, BiConsumer<String, Message> emailSender) {
        this.subscriptions = subscriptions;
        this.subscribers = subscribers;
        this.topics = topics;
        this.emailSender = emailSender;
    }

    public Subscription subscribeToTopic(String topicId, String subscriberId) {
        synchronized (topics) {
            Topic topic = requireTopic(topicId);
            Subscriber subscriber = requireSubscriber(subscriberId);
            if (!topic.isActive()) {
                throw new IllegalStateException("Topic is inactive: " + topicId);
            }
            if (subscriptions.findByTopic(topicId).stream().anyMatch(s -> s.getSubscriberId().equals(subscriberId))) {
                throw new DuplicateSubscriptionException(topicId, subscriberId);
            }

            Subscription subscription = subscriptions.save(new Subscription(UUID.randomUUID().toString(),
                    topicId, subscriberId, true, System.currentTimeMillis()));
            topic.getMessageSubject().addEmailSubscriber(subscriberId, new EmailSubscriber(subscriber.getEmail(), emailSender));
            if (subscriber.getRealtimeObserver() != null) {
                topic.getMessageSubject().addRealtimeSubscriber(subscriber.getRealtimeObserver());
            }
            return subscription;
        }
    }

    public void unsubscribeFromTopic(String topicId, String subscriberId) {
        synchronized (topics) {
            Topic topic = requireTopic(topicId);
            requireSubscriber(subscriberId);
            subscriptions.deactivateSubscription(topicId, subscriberId);
            topic.getMessageSubject().removeEmailSubscriber(subscriberId);
            topic.getMessageSubject().removeRealtimeSubscriber(subscriberId);
        }
    }

    private Topic requireTopic(String topicId) {
        return topics.findById(topicId).orElseThrow(() -> new TopicNotFoundException(topicId));
    }

    private Subscriber requireSubscriber(String subscriberId) {
        return subscribers.findById(subscriberId).orElseThrow(() -> new SubscriberNotFoundException(subscriberId));
    }
}
