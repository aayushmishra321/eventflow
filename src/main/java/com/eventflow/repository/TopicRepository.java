package com.eventflow.repository;

import com.eventflow.domain.Topic;
import java.util.List;
import java.util.Optional;

public interface TopicRepository {
    Topic save(Topic topic);
    List<Topic> findAll();
    List<Topic> findPage(int offset, int limit);
    Optional<Topic> findById(String topicId);
    void deleteById(String topicId);
}
