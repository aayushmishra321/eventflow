package com.eventflow.domain.observer;

import com.eventflow.domain.Message;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MessageSubject {
    private final Map<String, EmailSubscriber> emailSubscribers = new ConcurrentHashMap<>();
    private final Map<String, RealtimeSubscriber> realtimeSubscribers = new ConcurrentHashMap<>();

    public void addEmailSubscriber(String subscriberId, EmailSubscriber observer) {
        emailSubscribers.put(subscriberId, observer);
    }

    public void addRealtimeSubscriber(RealtimeSubscriber observer) {
        realtimeSubscribers.put(observer.getSubscriberId(), observer);
    }

    public void removeEmailSubscriber(String subscriberId) {
        emailSubscribers.remove(subscriberId);
    }

    public void removeRealtimeSubscriber(String subscriberId) {
        realtimeSubscribers.remove(subscriberId);
    }

    public void notify(Message message) {
        getEmailSubscribers().forEach(observer -> observer.update(message));
    }

    public boolean notifyRealtime(String subscriberId, Message message) {
        RealtimeSubscriber observer = realtimeSubscribers.get(subscriberId);
        if (observer == null) {
            return false;
        }
        observer.update(message);
        return true;
    }

    public List<EmailSubscriber> getEmailSubscribers() {
        return List.copyOf(emailSubscribers.values());
    }

    public List<RealtimeSubscriber> getRealtimeSubscribers() {
        return List.copyOf(realtimeSubscribers.values());
    }
}
