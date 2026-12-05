package com.eventflow.security;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "refresh_grants")
public class RefreshGrant {
    @Id
    private String digest;
    private String accountId;
    private long expiresAt;

    protected RefreshGrant() {}

    public RefreshGrant(String digest, String accountId, long expiresAt) {
        this.digest = digest;
        this.accountId = accountId;
        this.expiresAt = expiresAt;
    }

    public String digest() {
        return digest;
    }

    public String accountId() {
        return accountId;
    }

    public long expiresAt() {
        return expiresAt;
    }
}
