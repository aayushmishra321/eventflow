package com.eventflow.dto.response;

import com.eventflow.domain.Subscription;

public record SubscriptionResponse(String id, String topicId, String subscriberId, boolean active, long createdAt,
        String consumerGroup, String filterContains, boolean webhook) {
    public static SubscriptionResponse from(Subscription subscription) {
        return new SubscriptionResponse(subscription.getId(), subscription.getTopicId(),
                subscription.getSubscriberId(), subscription.isActive(), subscription.getCreatedAt(),
                subscription.getConsumerGroup(), subscription.getFilterContains(), subscription.isWebhook());
    }
}
