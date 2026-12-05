package com.eventflow.security;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@Profile("secure")
public class SocketTickets {
    private static final int CAPACITY = 4096;
    private static final long LIFETIME = Duration.ofSeconds(30).toMillis();
    private final Map<String, Ticket> issued = new HashMap<>();
    private final Clock clock;

    public SocketTickets(Clock clock) {
        this.clock = clock;
    }

    public synchronized String issue(String subscriberId) {
        long now = clock.millis();
        issued.values().removeIf(ticket -> ticket.expiresAt() <= now);
        if (issued.size() >= CAPACITY) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Socket ticket capacity reached");
        }
        String token = TokenSecrets.random();
        issued.put(TokenSecrets.digest(token), new Ticket(subscriberId, now + LIFETIME));
        return token;
    }

    public synchronized Optional<String> consume(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            return Optional.empty();
        }
        Ticket ticket = issued.remove(TokenSecrets.digest(token));
        return ticket != null && ticket.expiresAt() > clock.millis() ? Optional.of(ticket.subscriberId()) : Optional.empty();
    }

    private record Ticket(String subscriberId, long expiresAt) {}
}
