package com.eventflow.repository;

import com.eventflow.domain.Message;
import java.util.Optional;
import java.util.List;

public interface MessageRepository {
    Message save(Message message);
    Optional<Message> findById(String messageId);
    Optional<Message> findByIdempotencyKey(String topicId, String key);
    List<String> findExpiredIds(long now, int limit);
    long count();
    void deleteById(String messageId);
}
