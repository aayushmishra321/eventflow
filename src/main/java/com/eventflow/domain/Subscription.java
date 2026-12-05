package com.eventflow.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "subscriptions")
public class Subscription {
    @Id
    private String id;
    private String topicId;
    private String subscriberId;
    private volatile boolean isActive;
    private long createdAt;
    private String consumerGroup;
    private String filterContains;
    private boolean webhook;

    public Subscription() {}

    public Subscription(String id, String topicId, String subscriberId, boolean isActive, long createdAt) {
        this.id = id;
        this.topicId = topicId;
        this.subscriberId = subscriberId;
        this.isActive = isActive;
        this.createdAt = createdAt;
    }

    // Getters and Setters
    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTopicId() {
        return topicId;
    }

    public void setTopicId(String topicId) {
        this.topicId = topicId;
    }

    public String getSubscriberId() {
        return subscriberId;
    }

    public void setSubscriberId(String subscriberId) {
        this.subscriberId = subscriberId;
    }

    public boolean isActive() {
        return isActive;
    }

    public void setActive(boolean active) {
        isActive = active;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public String getConsumerGroup() { return consumerGroup; }

    public void setConsumerGroup(String consumerGroup) { this.consumerGroup = consumerGroup; }

    public String getFilterContains() { return filterContains; }

    public boolean isWebhook() { return webhook; }

    public void setWebhook(boolean webhook) { this.webhook = webhook; }

    public java.util.EnumSet<DeliveryChannel> deliveryChannels() {
        var channels = java.util.EnumSet.of(DeliveryChannel.REALTIME, DeliveryChannel.EMAIL);
        if (webhook) {
            channels.add(DeliveryChannel.WEBHOOK);
        }
        return channels;
    }

    public void setFilterContains(String filterContains) { this.filterContains = filterContains; }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return "Subscription{" +
                "id='" + id + '\'' +
                ", topicId='" + topicId + '\'' +
                ", subscriberId='" + subscriberId + '\'' +
                ", isActive=" + isActive +
                '}';
    }
}
