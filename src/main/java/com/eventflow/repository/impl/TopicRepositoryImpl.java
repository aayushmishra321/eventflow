package com.eventflow.repository.impl;

import com.eventflow.domain.Topic;
import com.eventflow.repository.TopicRepository;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@org.springframework.context.annotation.Profile("!postgres")
@org.springframework.stereotype.Repository
public class TopicRepositoryImpl implements TopicRepository {
    private final Map<String, Topic> topics = new ConcurrentHashMap<>();

    @Override
    public Topic save(Topic topic) {
        topics.put(topic.getId(), topic);
        return topic;
    }

    @Override
    public List<Topic> findAll() {
        return new ArrayList<>(topics.values());
    }

    @Override
    public List<Topic> findPage(int offset, int limit) {
        return topics.values().stream()
                .sorted(Comparator.comparingLong(Topic::getCreatedAt).thenComparing(Topic::getId))
                .skip(offset).limit(limit).toList();
    }

    @Override
    public Optional<Topic> findById(String topicId) {
        return Optional.ofNullable(topics.get(topicId));
    }

    @Override
    public void deleteById(String topicId) {
        topics.remove(topicId);
    }
}
