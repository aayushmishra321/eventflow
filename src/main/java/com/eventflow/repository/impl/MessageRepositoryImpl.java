package com.eventflow.repository.impl;

import com.eventflow.domain.Message;
import com.eventflow.repository.MessageRepository;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@org.springframework.context.annotation.Profile("!postgres")
@org.springframework.stereotype.Repository
public class MessageRepositoryImpl implements MessageRepository {
    private final Map<String, Message> messages = new ConcurrentHashMap<>();

    @Override
    public Message save(Message message) {
        messages.put(message.getId(), message);
        return message;
    }

    @Override
    public Optional<Message> findById(String messageId) {
        return Optional.ofNullable(messages.get(messageId));
    }

    @Override
    public Optional<Message> findByIdempotencyKey(String topicId, String key) {
        return messages.values().stream()
                .filter(message -> topicId.equals(message.getTopicId()) && key.equals(message.getIdempotencyKey()))
                .findFirst();
    }

    @Override
    public List<String> findExpiredIds(long now, int limit) {
        return messages.values().stream().filter(message -> message.isExpired(now))
                .sorted(Comparator.comparing(Message::getExpiresAt).thenComparing(Message::getId))
                .limit(limit).map(Message::getId).toList();
    }

    @Override
    public long count() {
        return messages.size();
    }

    @Override
    public void deleteById(String messageId) {
        messages.remove(messageId);
    }
}
