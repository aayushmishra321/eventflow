package com.eventflow.repository.postgres;

import com.eventflow.domain.Subscription;
import com.eventflow.repository.SubscriptionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("postgres")
@Transactional(readOnly = true)
public class PostgresSubscriptionRepository implements SubscriptionRepository {
    @PersistenceContext
    private EntityManager entities;

    @Override
    @Transactional
    public Subscription save(Subscription value) {
        return entities.merge(value);
    }

    @Override
    public List<Subscription> findByTopic(String topicId) {
        return entities.createQuery("select s from Subscription s where s.topicId = :id and s.isActive", Subscription.class)
                .setParameter("id", topicId).getResultList();
    }

    @Override
    public List<Subscription> findBySubscriber(String subscriberId) {
        return entities.createQuery("select s from Subscription s where s.subscriberId = :id and s.isActive", Subscription.class)
                .setParameter("id", subscriberId).getResultList();
    }

    @Override
    public boolean isActive(String id) {
        Subscription subscription = entities.find(Subscription.class, id);
        return subscription != null && subscription.isActive();
    }

    @Override
    @Transactional
    public void deactivateSubscription(String topicId, String subscriberId) {
        entities.createQuery("""
                update Subscription s set s.isActive = false
                where s.topicId = :topic and s.subscriberId = :subscriber and s.isActive
                """).setParameter("topic", topicId).setParameter("subscriber", subscriberId).executeUpdate();
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        Subscription value = entities.find(Subscription.class, id);
        if (value != null) {
            entities.remove(value);
        }
    }
}
