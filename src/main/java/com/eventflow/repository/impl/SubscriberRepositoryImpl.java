package com.eventflow.repository.impl;

import com.eventflow.domain.Subscriber;
import com.eventflow.repository.SubscriberRepository;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@org.springframework.context.annotation.Profile("!postgres")
@org.springframework.stereotype.Repository
public class SubscriberRepositoryImpl implements SubscriberRepository {
    private final Map<String, Subscriber> subscribers = new ConcurrentHashMap<>();

    @Override
    public Subscriber save(Subscriber subscriber) {
        subscribers.put(subscriber.getId(), subscriber);
        return subscriber;
    }

    @Override
    public Optional<Subscriber> findById(String subscriberId) {
        return Optional.ofNullable(subscribers.get(subscriberId));
    }

    @Override
    public List<Subscriber> findAll() {
        return new ArrayList<>(subscribers.values());
    }

    @Override
    public List<Subscriber> findPage(int offset, int limit) {
        return subscribers.values().stream()
                .sorted(Comparator.comparingLong(Subscriber::getCreatedAt).thenComparing(Subscriber::getId))
                .skip(offset).limit(limit).toList();
    }

    @Override
    public void updateOnlineStatus(String subscriberId, boolean isOnline, String connectionId) {
        Subscriber subscriber = subscribers.get(subscriberId);
        if (subscriber != null) {
            subscriber.setOnline(isOnline);
            subscriber.setRealtimeConnectionId(connectionId);
            subscriber.setLastHeartbeat(System.currentTimeMillis());
        }
    }

    @Override
    public void deleteById(String subscriberId) {
        subscribers.remove(subscriberId);
    }
}
