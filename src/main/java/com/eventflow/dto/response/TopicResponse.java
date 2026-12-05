package com.eventflow.dto.response;

import com.eventflow.domain.Topic;

public record TopicResponse(String id, String name, boolean active, long createdAt, Long retentionSeconds) {
    public static TopicResponse from(Topic topic) {
        return new TopicResponse(topic.getId(), topic.getName(), topic.isActive(), topic.getCreatedAt(), topic.getRetentionSeconds());
    }
}
