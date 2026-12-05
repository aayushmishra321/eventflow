package com.eventflow.repository.postgres;

import com.eventflow.domain.Topic;
import com.eventflow.repository.TopicRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("postgres")
@Transactional(readOnly = true)
public class PostgresTopicRepository implements TopicRepository {
    @PersistenceContext
    private EntityManager entities;

    @Override
    @Transactional
    public Topic save(Topic value) {
        return entities.merge(value);
    }


    @Override
    public Optional<Topic> findById(String id) {
        return Optional.ofNullable(entities.find(Topic.class, id));
    }

    @Override
    public List<Topic> findAll() {
        return entities.createQuery("select t from Topic t order by t.createdAt, t.id", Topic.class)
                .getResultList();
    }

    @Override
    public List<Topic> findPage(int offset, int limit) {
        return entities.createQuery("select t from Topic t order by t.createdAt, t.id", Topic.class)
                .setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        Topic value = entities.find(Topic.class, id);
        if (value != null) {
            entities.remove(value);
        }
    }
}
