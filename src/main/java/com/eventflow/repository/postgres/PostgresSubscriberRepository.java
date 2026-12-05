package com.eventflow.repository.postgres;

import com.eventflow.domain.Subscriber;
import com.eventflow.repository.SubscriberRepository;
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
public class PostgresSubscriberRepository implements SubscriberRepository {
    @PersistenceContext
    private EntityManager entities;

    @Override
    @Transactional
    public Subscriber save(Subscriber value) {
        return entities.merge(value);
    }

    @Override
    public Optional<Subscriber> findById(String id) {
        return Optional.ofNullable(entities.find(Subscriber.class, id));
    }

    @Override
    public List<Subscriber> findAll() {
        return entities.createQuery("select s from Subscriber s order by s.createdAt, s.id", Subscriber.class)
                .getResultList();
    }

    @Override
    public List<Subscriber> findPage(int offset, int limit) {
        return entities.createQuery("select s from Subscriber s order by s.createdAt, s.id", Subscriber.class)
                .setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    @Override
    @Transactional
    public void updateOnlineStatus(String subscriberId, boolean online, String connectionId) {
        entities.createQuery("update Subscriber s set s.lastHeartbeat = :now where s.id = :id")
                .setParameter("now", System.currentTimeMillis()).setParameter("id", subscriberId).executeUpdate();
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        Subscriber value = entities.find(Subscriber.class, id);
        if (value != null) {
            entities.remove(value);
        }
    }
}
