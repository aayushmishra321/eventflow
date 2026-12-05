package com.eventflow.service;

import com.eventflow.domain.Topic;
import com.eventflow.exception.TopicNotFoundException;
import com.eventflow.repository.TopicRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class TopicService {
    private final TopicRepository topics;

    public TopicService(TopicRepository topics) {
        this.topics = topics;
    }

    public Topic createTopic(String name) {
        return topics.save(new Topic(UUID.randomUUID().toString(), name, true, System.currentTimeMillis()));
    }

    public List<Topic> getAllTopics() {
        return topics.findAll();
    }

    public void deactivateTopic(String topicId) {
        synchronized (topics) {
            topics.findById(topicId).orElseThrow(() -> new TopicNotFoundException(topicId)).setActive(false);
        }
    }
}
