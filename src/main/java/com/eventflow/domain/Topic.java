package com.eventflow.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;


@Entity
@Table(name = "topics")
public class Topic {
    @Id
    private String id;
    private String name;
    private volatile boolean isActive;
    private long createdAt;
    private String ownerId;
    private Long retentionSeconds;

    public Topic() {
    }

    public Topic(String id, String name, boolean isActive, long createdAt) {
        this.id = id;
        this.name = name;
        this.isActive = isActive;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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

    public String getOwnerId() {
        return ownerId;
    }

    public Long getRetentionSeconds() { return retentionSeconds; }

    public void setRetentionSeconds(Long retentionSeconds) { this.retentionSeconds = retentionSeconds; }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return "Topic{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", isActive=" + isActive +
                '}';
    }
}
