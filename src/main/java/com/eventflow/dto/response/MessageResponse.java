package com.eventflow.dto.response;

import com.eventflow.domain.Message;
import com.eventflow.domain.Priority;

public record MessageResponse(String id, String topicId, String content, long timestamp, Priority priority,
        String correlationId, Long expiresAt) {
    public static MessageResponse from(Message message) {
        return new MessageResponse(message.getId(), message.getTopicId(), message.getContent(),
                message.getTimestamp(), message.getPriority(), message.getCorrelationId(), message.getExpiresAt());
    }
}
