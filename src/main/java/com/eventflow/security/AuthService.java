package com.eventflow.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("secure")
public class AuthService {
    private final AuthStore store;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final Clock clock;
    private final Duration accessTtl;
    private final Duration refreshTtl;
    private final String issuer;
    private final String dummyHash;

    public AuthService(AuthStore store, PasswordEncoder passwords, JwtEncoder jwt, Clock clock,
            @Value("${eventflow.auth.access-ttl:15m}") Duration accessTtl,
            @Value("${eventflow.auth.refresh-ttl:7d}") Duration refreshTtl,
            @Value("${eventflow.auth.issuer:eventflow}") String issuer) {
        if (accessTtl.isZero() || accessTtl.isNegative() || refreshTtl.compareTo(accessTtl) <= 0) {
            throw new IllegalArgumentException("Refresh tokens must outlive access tokens");
        }
        this.store = store;
        this.passwords = passwords;
        this.jwt = jwt;
        this.clock = clock;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
        this.issuer = issuer;
        this.dummyHash = passwords.encode(TokenSecrets.random());
    }

    public Account register(String email, String password, Account.Role role) {
        if (role == Account.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator accounts require bootstrap");
        }
        return createAccount(email, password, role);
    }

    public void bootstrapAdmin(String email, String password) {
        var existing = store.findByEmail(normalize(email));
        if (existing.isEmpty()) {
            createAccount(email, password, Account.Role.ADMIN);
        } else if (existing.get().role() != Account.Role.ADMIN) {
            throw new IllegalStateException("The configured admin email belongs to a non-admin account");
        }
    }

    private Account createAccount(String email, String password, Account.Role role) {
        if (password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use at least 12 characters and at most 72 UTF-8 bytes");
        }
        try {
            return store.create(new Account(UUID.randomUUID().toString(), normalize(email), passwords.encode(password), role));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
    }

    public Tokens login(String email, String password) {
        var account = store.findByEmail(normalize(email));
        String storedHash = account.map(Account::passwordHash).orElse(dummyHash);
        if (password.getBytes(StandardCharsets.UTF_8).length > 72 || !passwords.matches(password, storedHash) || account.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        Instant now = clock.instant();
        String refresh = TokenSecrets.random();
        store.saveRefresh(new RefreshGrant(TokenSecrets.digest(refresh), account.get().id(), now.plus(refreshTtl).toEpochMilli()));
        return tokens(account.get(), refresh, now);
    }

    public Tokens rotate(String refresh) {
        Instant now = clock.instant();
        String replacement = TokenSecrets.random();
        String accountId = store.rotate(TokenSecrets.digest(refresh), TokenSecrets.digest(replacement), now.toEpochMilli(),
                        now.plus(refreshTtl).toEpochMilli())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));
        return tokens(store.findById(accountId).orElseThrow(), replacement, now);
    }

    public void revoke(String refresh) {
        store.revoke(TokenSecrets.digest(refresh));
    }

    @Scheduled(fixedDelayString = "15m")
    void removeExpiredGrants() {
        store.pruneExpired(clock.millis());
    }

    private Tokens tokens(Account account, String refresh, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(account.id()).issuedAt(now)
                .expiresAt(now.plus(accessTtl)).id(UUID.randomUUID().toString()).audience(List.of("eventflow-api"))
                .claim("roles", List.of(account.role().name())).build();
        String access = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new Tokens(access, refresh, accessTtl.toSeconds());
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public record Tokens(String accessToken, String refreshToken, long expiresIn) {}
}
