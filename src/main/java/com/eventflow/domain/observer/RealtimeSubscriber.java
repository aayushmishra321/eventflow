package com.eventflow.domain.observer;

import com.eventflow.domain.Message;
import java.util.function.Consumer;

public class RealtimeSubscriber implements SubscriberObserver {
    private final String connectionId;
    private final String subscriberId;
    private final Consumer<Message> sender;

    public RealtimeSubscriber(String connectionId, String subscriberId, Consumer<Message> sender) {
        this.connectionId = connectionId;
        this.subscriberId = subscriberId;
        this.sender = sender;
    }

    @Override
    public void update(Message message) {
        sender.accept(message);
    }

    public String getConnectionId() {
        return connectionId;
    }

    public String getSubscriberId() {
        return subscriberId;
    }
}
