package com.eventflow.repository;

import com.eventflow.domain.Subscriber;
import java.util.List;
import java.util.Optional;

public interface SubscriberRepository {
    Subscriber save(Subscriber subscriber);
    Optional<Subscriber> findById(String subscriberId);
    List<Subscriber> findAll();
    List<Subscriber> findPage(int offset, int limit);
    void updateOnlineStatus(String subscriberId, boolean isOnline, String connectionId);
    void deleteById(String subscriberId);
}
