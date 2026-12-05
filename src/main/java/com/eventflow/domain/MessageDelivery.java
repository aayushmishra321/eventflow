package com.eventflow.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "message_deliveries")
public class MessageDelivery {
    @Id
    private String id;
    private String messageId;
    private String subscriberId;
    private String subscriptionId;
    @Enumerated(EnumType.STRING)
    private DeliveryChannel channel;
    @Enumerated(EnumType.STRING)
    private volatile DeliveryStatus status;
    private long createdAt;
    private volatile Long acknowledgedAt;
    private volatile int attemptCount;
    private volatile long nextAttemptAt;
    private String leaseToken;
    private volatile String failureReason;
    private volatile Long completedAt;

    public MessageDelivery() {}

    public MessageDelivery(String id, String messageId, String subscriberId, String subscriptionId, DeliveryChannel channel,
                           DeliveryStatus status, long createdAt, Long acknowledgedAt) {
        this.id = id;
        this.messageId = messageId;
        this.subscriberId = subscriberId;
        this.subscriptionId = subscriptionId;
        this.channel = channel;
        this.status = status;
        this.createdAt = createdAt;
        this.acknowledgedAt = acknowledgedAt;
    }

    // Getters and Setters
    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public String getSubscriberId() {
        return subscriberId;
    }

    public void setSubscriberId(String subscriberId) {
        this.subscriberId = subscriberId;
    }

    public String getSubscriptionId() {
        return subscriptionId;
    }

    public DeliveryChannel getChannel() {
        return channel;
    }

    public void setChannel(DeliveryChannel channel) {
        this.channel = channel;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public void setStatus(DeliveryStatus status) {
        this.status = status;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public Long getAcknowledgedAt() {
        return acknowledgedAt;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public long getNextAttemptAt() {
        return nextAttemptAt;
    }

    public String getLeaseToken() {
        return leaseToken;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Long getCompletedAt() {
        return completedAt;
    }

    public boolean canClaim(DeliveryChannel expected, long now) {
        return channel == expected && nextAttemptAt <= now
                && (status == DeliveryStatus.PENDING || status == DeliveryStatus.RETRYING || status == DeliveryStatus.PROCESSING);
    }

    public DeliveryAttempt claim(DeliveryChannel expected, long now, long leaseUntil, int maxAttempts, String token) {
        if (!canClaim(expected, now)) {
            return null;
        }
        if (attemptCount >= maxAttempts) {
            finishAttempt(DeliveryStatus.DEAD_LETTER, 0, "Delivery lease expired after the last attempt");
            return null;
        }
        status = DeliveryStatus.PROCESSING;
        attemptCount++;
        leaseToken = token;
        nextAttemptAt = leaseUntil;
        return new DeliveryAttempt(id, messageId, subscriberId, attemptCount, token);
    }

    public void finishAttempt(DeliveryStatus outcome, long nextAttempt, String reason) {
        nextAttemptAt = nextAttempt;
        failureReason = reason;
        leaseToken = null;
        if (outcome == DeliveryStatus.DELIVERED) {
            completedAt = System.currentTimeMillis();
        }
        status = outcome;
    }

    public boolean requeueDeadLetter() {
        if (status != DeliveryStatus.DEAD_LETTER) {
            return false;
        }
        attemptCount = 0;
        finishAttempt(DeliveryStatus.PENDING, 0, null);
        return true;
    }

    public record DeliveryAttempt(String deliveryId, String messageId, String subscriberId, int number, String token) {}

    public void setAcknowledgedAt(Long acknowledgedAt) {
        this.acknowledgedAt = acknowledgedAt;
    }

    @Override
    public String toString() {
        return "MessageDelivery{" +
                "id='" + id + '\'' +
                ", messageId='" + messageId + '\'' +
                ", subscriberId='" + subscriberId + '\'' +
                ", channel=" + channel +
                ", status=" + status +
                '}';
    }
}
