package com.eventflow.repository.impl;

import com.eventflow.domain.Subscription;
import com.eventflow.repository.SubscriptionRepository;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@org.springframework.context.annotation.Profile("!postgres")
@org.springframework.stereotype.Repository
public class SubscriptionRepositoryImpl implements SubscriptionRepository {
    private final Map<String, Subscription> subscriptions = new ConcurrentHashMap<>();

    @Override
    public Subscription save(Subscription subscription) {
        subscriptions.put(subscription.getId(), subscription);
        return subscription;
    }

    @Override
    public List<Subscription> findByTopic(String topicId) {
        return subscriptions.values().stream()
                .filter(sub -> sub.getTopicId().equals(topicId) && sub.isActive())
                .collect(Collectors.toList());
    }

    @Override
    public List<Subscription> findBySubscriber(String subscriberId) {
        return subscriptions.values().stream()
                .filter(sub -> sub.getSubscriberId().equals(subscriberId) && sub.isActive())
                .collect(Collectors.toList());
    }

    @Override
    public boolean isActive(String id) {
        Subscription subscription = subscriptions.get(id);
        return subscription != null && subscription.isActive();
    }

    @Override
    public void deactivateSubscription(String topicId, String subscriberId) {
        subscriptions.values().stream()
                .filter(sub -> sub.getTopicId().equals(topicId) && sub.getSubscriberId().equals(subscriberId))

                .forEach(sub -> sub.setActive(false));
    }

    @Override
    public void deleteById(String subscriptionId) {
        subscriptions.remove(subscriptionId);
    }
}
