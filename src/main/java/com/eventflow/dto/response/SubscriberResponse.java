package com.eventflow.dto.response;

import com.eventflow.domain.Subscriber;

public record SubscriberResponse(String id, String email, boolean online, long createdAt, long lastHeartbeat) {
    public static SubscriberResponse from(Subscriber subscriber) {
        return new SubscriberResponse(subscriber.getId(), subscriber.getEmail(), subscriber.isOnline(),
                subscriber.getCreatedAt(), subscriber.getLastHeartbeat());
    }
}
