package com.eventflow.messaging;

import java.util.Arrays;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

@Component
public class TopicLocks {
    private final ReentrantLock[] locks = new ReentrantLock[256];

    public TopicLocks() {
        Arrays.setAll(locks, index -> new ReentrantLock());
    }

    public <T> T within(String topicId, Supplier<T> operation) {
        var lock = locks[Math.floorMod(topicId.hashCode(), locks.length)];
        lock.lock();
        try {
            return operation.get();
        } finally {
            lock.unlock();
        }
    }

    public void runWithin(String topicId, Runnable operation) {
        within(topicId, () -> {
            operation.run();
            return null;
        });
    }
}
