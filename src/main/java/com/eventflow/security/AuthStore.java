package com.eventflow.security;

import java.util.Optional;
import java.util.List;

public interface AuthStore {
    Account create(Account account);
    Optional<Account> findByEmail(String email);
    Optional<Account> findById(String id);
    List<Account> findPublishers(int offset, int limit);
    void saveRefresh(RefreshGrant grant);
    Optional<String> rotate(String digest, String replacementDigest, long now, long expiresAt);
    void revoke(String digest);
    void pruneExpired(long now);
}
