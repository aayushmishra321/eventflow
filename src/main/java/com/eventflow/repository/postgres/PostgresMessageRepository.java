package com.eventflow.repository.postgres;

import com.eventflow.domain.Message;
import com.eventflow.repository.MessageRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Optional;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("postgres")
@Transactional(readOnly = true)
public class PostgresMessageRepository implements MessageRepository {
    @PersistenceContext
    private EntityManager entities;

    @Override
    @Transactional
    public Message save(Message value) {
        return entities.merge(value);
    }

    @Override
    public Optional<Message> findById(String id) {
        return Optional.ofNullable(entities.find(Message.class, id));
    }

    @Override
    public Optional<Message> findByIdempotencyKey(String topicId, String key) {
        return entities.createQuery("""
                select m from Message m where m.topicId = :topicId and m.idempotencyKey = :key
                """, Message.class).setParameter("topicId", topicId).setParameter("key", key)
                .setMaxResults(1).getResultList().stream().findFirst();
    }

    @Override
    public List<String> findExpiredIds(long now, int limit) {
        return entities.createQuery("select m.id from Message m where m.expiresAt <= :now order by m.expiresAt, m.id", String.class)
                .setParameter("now", now).setMaxResults(limit).getResultList();
    }

    @Override
    public long count() {
        return entities.createQuery("select count(m) from Message m", Long.class).getSingleResult();
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        Message value = entities.find(Message.class, id);
        if (value != null) {
            entities.remove(value);
        }
    }
}
