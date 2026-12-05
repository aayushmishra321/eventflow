package com.eventflow.domain.observer;

import com.eventflow.domain.Message;

public interface SubscriberObserver {
    void update(Message message);
}
