package com.eventflow.service;

import com.eventflow.domain.Topic;
import com.eventflow.exception.TopicNotFoundException;
import com.eventflow.repository.TopicRepository;
import com.eventflow.messaging.TopicLocks;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class TopicService {
    private final TopicRepository topics;
    private final TopicLocks locks;

    public TopicService(TopicRepository topics, TopicLocks locks) {
        this.topics = topics;
        this.locks = locks;
    }

    public Topic createTopic(String name) {
        return createTopic(name, null);
    }

    public Topic createTopic(String name, String ownerId) {
        return createTopic(name, ownerId, null);
    }

    public Topic createTopic(String name, String ownerId, Long retentionSeconds) {
        var topic = new Topic(UUID.randomUUID().toString(), name, true, System.currentTimeMillis());
        topic.setOwnerId(ownerId);
        topic.setRetentionSeconds(retentionSeconds);
        return topics.save(topic);
    }

    public List<Topic> getAllTopics() {
        return topics.findAll();
    }

    public List<Topic> getTopics(int offset, int limit) {
        return topics.findPage(offset, limit);
    }

    public void deactivateTopic(String topicId) {
        locks.runWithin(topicId, () -> {
            Topic topic = topics.findById(topicId).orElseThrow(() -> new TopicNotFoundException(topicId));
            topic.setActive(false);
            topics.save(topic);
        });
    }
}
