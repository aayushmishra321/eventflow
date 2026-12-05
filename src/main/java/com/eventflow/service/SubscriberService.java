package com.eventflow.service;

import com.eventflow.domain.Message;
import com.eventflow.domain.Subscriber;
import com.eventflow.domain.Subscription;
import com.eventflow.domain.observer.RealtimeSubscriber;
import com.eventflow.exception.SubscriberNotFoundException;
import com.eventflow.repository.SubscriberRepository;
import com.eventflow.repository.SubscriptionRepository;
import com.eventflow.repository.TopicRepository;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

@Service
public class SubscriberService {
    private final SubscriberRepository subscribers;
    private final SubscriptionRepository subscriptions;
    private final TopicRepository topics;
    private final MessageService messages;

    public SubscriberService(SubscriberRepository subscribers, SubscriptionRepository subscriptions,
            TopicRepository topics, MessageService messages) {
        this.subscribers = subscribers;
        this.subscriptions = subscriptions;
        this.topics = topics;
        this.messages = messages;
    }

    public Subscriber registerSubscriber(String email) {
        long now = System.currentTimeMillis();
        return subscribers.save(new Subscriber(UUID.randomUUID().toString(), email, null, false, now, now));
    }

    public Subscriber getSubscriber(String subscriberId) {
        return subscribers.findById(subscriberId).orElseThrow(() -> new SubscriberNotFoundException(subscriberId));
    }

    public void goOnline(String subscriberId, String connectionId, Consumer<Message> sender) {
        synchronized (topics) {
            Subscriber subscriber = getSubscriber(subscriberId);
            RealtimeSubscriber observer = new RealtimeSubscriber(connectionId, subscriberId, sender);
            subscriber.setRealtimeObserver(observer);
            subscribers.updateOnlineStatus(subscriberId, true, connectionId);

            for (Subscription subscription : subscriptions.findBySubscriber(subscriberId)) {
                topics.findById(subscription.getTopicId()).ifPresent(topic -> {
                    topic.getMessageSubject().addRealtimeSubscriber(observer);
                    messages.replay(topic, subscriberId);
                });
            }
        }
    }

    public void goOffline(String subscriberId, String connectionId) {
        synchronized (topics) {
            Subscriber subscriber = getSubscriber(subscriberId);
            if (!connectionId.equals(subscriber.getRealtimeConnectionId())) {
                return;
            }
            subscriber.setRealtimeObserver(null);
            subscribers.updateOnlineStatus(subscriberId, false, null);
            for (Subscription subscription : subscriptions.findBySubscriber(subscriberId)) {
                topics.findById(subscription.getTopicId()).ifPresent(
                        topic -> topic.getMessageSubject().removeRealtimeSubscriber(subscriberId));
            }
        }
    }
}
