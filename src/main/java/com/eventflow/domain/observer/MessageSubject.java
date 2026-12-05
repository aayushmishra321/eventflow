package com.eventflow.domain.observer;

import java.util.Map;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class MessageSubject {
    private final Map<String, RealtimeSubscriber> realtimeSubscribers = new ConcurrentHashMap<>();

    public void addRealtimeSubscriber(RealtimeSubscriber observer) {
        realtimeSubscribers.put(observer.getSubscriberId(), observer);
    }

    public void removeRealtimeSubscriber(String subscriberId, RealtimeSubscriber observer) {
        realtimeSubscribers.remove(subscriberId, observer);
    }

    public RealtimeSubscriber connection(String subscriberId) {
        return realtimeSubscribers.get(subscriberId);
    }

    public List<String> onlineSubscribers() {
        return List.copyOf(realtimeSubscribers.keySet());
    }
}
