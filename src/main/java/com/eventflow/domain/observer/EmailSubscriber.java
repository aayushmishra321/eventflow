package com.eventflow.domain.observer;

import com.eventflow.domain.Message;
import java.util.function.BiConsumer;

public class EmailSubscriber implements SubscriberObserver {
    private final String email;
    private final BiConsumer<String, Message> sender;

    public EmailSubscriber(String email, BiConsumer<String, Message> sender) {
        this.email = email;
        this.sender = sender;
    }

    @Override
    public void update(Message message) {
        sender.accept(email, message);
    }

    public String getEmail() {
        return email;
    }
}
