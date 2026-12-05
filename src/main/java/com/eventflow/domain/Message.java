package com.eventflow.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "messages")
public class Message {
    @Id
    private String id;
    private String topicId;
    @Column(length = 10000)
    private String content;
    @Column(name = "published_at")
    private long timestamp;
    @Column(length = 128)
    private String idempotencyKey;
    private String correlationId;
    private Long ttlSeconds;
    private Long expiresAt;
    @Enumerated(EnumType.STRING)
    private Priority priority = Priority.MEDIUM;

    public Message() {}

    public Message(String id, String topicId, String content, long timestamp) {
        this.id = id;
        this.topicId = topicId;
        this.content = content;
        this.timestamp = timestamp;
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

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public Priority getPriority() {
        return priority;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getCorrelationId() { return correlationId; }

    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }

    public Long getTtlSeconds() { return ttlSeconds; }

    public void setTtlSeconds(Long ttlSeconds) { this.ttlSeconds = ttlSeconds; }

    public Long getExpiresAt() { return expiresAt; }

    public void setExpiresAt(Long expiresAt) { this.expiresAt = expiresAt; }

    public boolean isExpired(long now) { return expiresAt != null && expiresAt <= now; }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public void setPriority(Priority priority) {
        this.priority = priority == null ? Priority.MEDIUM : priority;
    }

    @Override
    public String toString() {
        return "Message{" +
                "id='" + id + '\'' +
                ", topicId='" + topicId + '\'' +
                ", content='" + content + '\'' +
                ", timestamp=" + timestamp +
                '}';
    }
}
