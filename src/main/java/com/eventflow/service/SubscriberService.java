package com.eventflow.service;

import com.eventflow.domain.Message;
import com.eventflow.domain.Subscriber;
import com.eventflow.domain.Subscription;
import com.eventflow.domain.observer.MessageSubject;
import com.eventflow.domain.observer.RealtimeSubscriber;
import com.eventflow.exception.SubscriberNotFoundException;
import com.eventflow.repository.SubscriberRepository;
import com.eventflow.repository.SubscriptionRepository;
import java.util.UUID;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

@Service
public class SubscriberService {
    private final SubscriberRepository subscribers;
    private final SubscriptionRepository subscriptions;
    private final MessageService messages;
    private final MessageSubject subject;

    public SubscriberService(SubscriberRepository subscribers, SubscriptionRepository subscriptions,
            MessageService messages, MessageSubject subject) {
        this.subscribers = subscribers;
        this.subscriptions = subscriptions;
        this.messages = messages;
        this.subject = subject;
    }

    public Subscriber registerSubscriber(String email) {
        long now = System.currentTimeMillis();
        return subscribers.save(new Subscriber(UUID.randomUUID().toString(), email, null, false, now, now));
    }

    public Subscriber registerSubscriberForAccount(String accountId, String email) {
        synchronized (subscribers) {
            return subscribers.findById(accountId).orElseGet(() -> {
                long now = System.currentTimeMillis();
                return subscribers.save(new Subscriber(accountId, email, null, false, now, now));
            });
        }
    }

    public Subscriber getSubscriber(String subscriberId) {
        Subscriber subscriber = subscribers.findById(subscriberId)
                .orElseThrow(() -> new SubscriberNotFoundException(subscriberId));
        return withPresence(subscriber);
    }

    public List<Subscriber> findPage(int offset, int limit) {
        return subscribers.findPage(offset, limit).stream().map(this::withPresence).toList();
    }

    private Subscriber withPresence(Subscriber subscriber) {
        var connection = subject.connection(subscriber.getId());
        return new Subscriber(subscriber.getId(), subscriber.getEmail(),
                connection == null ? null : connection.getConnectionId(), connection != null,
                subscriber.getCreatedAt(), subscriber.getLastHeartbeat());
    }

    public void goOnline(String subscriberId, String connectionId, Consumer<Message> sender) {
        getSubscriber(subscriberId);
        var observer = new RealtimeSubscriber(connectionId, subscriberId, sender);
        subscribers.updateOnlineStatus(subscriberId, true, connectionId);
        subject.addRealtimeSubscriber(observer);

        for (Subscription subscription : subscriptions.findBySubscriber(subscriberId)) {
            messages.replay(subscription, observer);
        }
    }

    public void goOffline(String subscriberId, String connectionId) {
        var observer = subject.connection(subscriberId);
        if (observer != null && connectionId.equals(observer.getConnectionId())) {
            subject.removeRealtimeSubscriber(subscriberId, observer);
        }
    }
}
