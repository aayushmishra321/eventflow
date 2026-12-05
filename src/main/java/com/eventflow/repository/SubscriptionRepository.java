package com.eventflow.repository;

import com.eventflow.domain.Subscription;
import java.util.List;

public interface SubscriptionRepository {
    Subscription save(Subscription subscription);
    List<Subscription> findByTopic(String topicId);
    List<Subscription> findBySubscriber(String subscriberId);
    boolean isActive(String subscriptionId);
    void deactivateSubscription(String topicId, String subscriberId);
    void deleteById(String subscriptionId);
}
