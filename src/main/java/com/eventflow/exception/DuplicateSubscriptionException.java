package com.eventflow.exception;

public class DuplicateSubscriptionException extends RuntimeException {
    public DuplicateSubscriptionException(String topicId, String subscriberId) {
        super("Subscriber " + subscriberId + " is already subscribed to topic " + topicId);
    }
}
