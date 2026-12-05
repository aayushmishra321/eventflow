package com.eventflow.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.filter.OncePerRequestFilter;

final class ApiRateLimitFilter extends OncePerRequestFilter {
    private static final int MAX_CLIENTS = 8192;
    private static final long WINDOW = Duration.ofMinutes(1).toMillis();
    private final Map<String, Window> counts = new HashMap<>();
    private final Clock clock;
    private final int requests;
    private final int authRequests;

    ApiRateLimitFilter(Clock clock, int requests, int authRequests) {
        if (requests < 1 || authRequests < 1) {
            throw new IllegalArgumentException("Rate limits must be positive");
        }
        this.clock = clock;
        this.requests = requests;
        this.authRequests = authRequests;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !path.startsWith("/api/") && !path.equals("/ws/messages");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean credentials = switch (request.getServletPath()) {
            case "/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout" -> true;
            default -> false;
        };
        if (!allow(request.getRemoteAddr() + (credentials ? ":auth" : ":api"), credentials ? authRequests : requests)) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("application/problem+json");
            response.getWriter().write("{\"status\":429,\"title\":\"Too Many Requests\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private synchronized boolean allow(String key, int limit) {
        long now = clock.millis();
        Window active = counts.get(key);
        if (active == null || active.expiresAt() <= now) {
            if (counts.size() >= MAX_CLIENTS && active == null) {
                counts.values().removeIf(window -> window.expiresAt() <= now);
                if (counts.size() >= MAX_CLIENTS) {
                    return false;
                }
            }
            counts.put(key, new Window(now + WINDOW, 1));
            return true;
        }
        if (active.requests() >= limit) {
            return false;
        }
        counts.put(key, new Window(active.expiresAt(), active.requests() + 1));
        return true;
    }

    private record Window(long expiresAt, int requests) {}
}
