package com.eventflow.security;

import java.util.Map;
import java.util.List;
import java.util.Comparator;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

@Repository
@Profile("secure & !postgres")
public class MemoryAuthStore implements AuthStore {
    private final Map<String, Account> byEmail = new ConcurrentHashMap<>();
    private final Map<String, Account> byId = new ConcurrentHashMap<>();
    private final Map<String, RefreshGrant> grants = new ConcurrentHashMap<>();

    @Override
    public Account create(Account account) {
        if (byEmail.putIfAbsent(account.email(), account) != null) {
            throw new DuplicateKeyException("Email is already registered");
        }
        byId.put(account.id(), account);
        return account;
    }

    @Override
    public Optional<Account> findByEmail(String email) {
        return Optional.ofNullable(byEmail.get(email));
    }

    @Override
    public Optional<Account> findById(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public List<Account> findPublishers(int offset, int limit) {
        return byEmail.values().stream().filter(account -> account.role() == Account.Role.PUBLISHER)
                .sorted(Comparator.comparing(Account::email)).skip(offset).limit(limit).toList();
    }

    @Override
    public void saveRefresh(RefreshGrant grant) {
        grants.put(grant.digest(), grant);
    }

    @Override
    public Optional<String> rotate(String digest, String replacementDigest, long now, long expiresAt) {
        RefreshGrant old = grants.remove(digest);
        if (old == null || old.expiresAt() <= now) {
            return Optional.empty();
        }
        saveRefresh(new RefreshGrant(replacementDigest, old.accountId(), expiresAt));
        return Optional.of(old.accountId());
    }

    @Override
    public void revoke(String digest) {
        grants.remove(digest);
    }

    @Override
    public void pruneExpired(long now) {
        grants.values().removeIf(grant -> grant.expiresAt() <= now);
    }
}
