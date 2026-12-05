package com.eventflow.messaging;

import com.eventflow.domain.Priority;
import java.time.Duration;

@FunctionalInterface
public interface SchedulingPolicy {
    int rank(Priority priority, long waitingNanos);

    static SchedulingPolicy fifo() {
        return (priority, waiting) -> 0;
    }

    static SchedulingPolicy agingPriority(Duration threshold) {
        if (threshold.isNegative() || threshold.isZero()) {
            throw new IllegalArgumentException("Priority aging threshold must be positive");
        }
        long ageNanos = threshold.toNanos();
        return (priority, waiting) -> waiting >= ageNanos ? Priority.values().length : priority.ordinal();
    }
}
