package com.eventflow.security;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.util.Optional;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("secure & postgres")
@Transactional(readOnly = true)
public class PostgresAuthStore implements AuthStore {
    @PersistenceContext
    private EntityManager entities;

    @Override
    @Transactional
    public Account create(Account account) {
        entities.persist(account);
        entities.flush();
        return account;
    }

    @Override
    public Optional<Account> findByEmail(String email) {
        return entities.createQuery("select a from Account a where a.email = :email", Account.class)
                .setParameter("email", email).setMaxResults(1).getResultList().stream().findFirst();
    }

    @Override
    public Optional<Account> findById(String id) {
        return Optional.ofNullable(entities.find(Account.class, id));
    }

    @Override
    public List<Account> findPublishers(int offset, int limit) {
        return entities.createQuery("select a from Account a where a.role = :role order by a.email", Account.class)
                .setParameter("role", Account.Role.PUBLISHER).setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    @Override
    @Transactional
    public void saveRefresh(RefreshGrant grant) {
        entities.persist(grant);
    }

    @Override
    @Transactional
    public Optional<String> rotate(String digest, String replacementDigest, long now, long expiresAt) {
        RefreshGrant old = entities.find(RefreshGrant.class, digest, LockModeType.PESSIMISTIC_WRITE);
        if (old == null) {
            return Optional.empty();
        }
        entities.remove(old);
        if (old.expiresAt() <= now) {
            return Optional.empty();
        }
        saveRefresh(new RefreshGrant(replacementDigest, old.accountId(), expiresAt));
        return Optional.of(old.accountId());
    }

    @Override
    @Transactional
    public void revoke(String digest) {
        entities.createQuery("delete from RefreshGrant r where r.digest = :digest")
                .setParameter("digest", digest).executeUpdate();
    }

    @Override
    @Transactional
    public void pruneExpired(long now) {
        entities.createQuery("delete from RefreshGrant r where r.expiresAt <= :now")
                .setParameter("now", now).executeUpdate();
    }
}
