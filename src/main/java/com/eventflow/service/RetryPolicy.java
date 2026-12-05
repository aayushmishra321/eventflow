package com.eventflow.service;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

public record RetryPolicy(int maxAttempts, Duration initialDelay, Duration maxDelay) {
    public RetryPolicy {
        if (maxAttempts < 1 || maxAttempts > 32 || initialDelay.toMillis() < 1
                || maxDelay.compareTo(initialDelay) < 0 || maxDelay.compareTo(Duration.ofDays(1)) > 0) {
            throw new IllegalArgumentException("Invalid delivery retry settings");
        }
    }

    public long delayMillis(int attempt) {
        long cap = maxDelay.toMillis();
        long initial = initialDelay.toMillis();
        long exponential = initial << Math.min(30, Math.max(0, attempt - 1));
        long upper = Math.min(exponential, cap);
        return ThreadLocalRandom.current().nextLong(Math.max(1, (upper + 1) / 2), upper + 1);
    }
}
