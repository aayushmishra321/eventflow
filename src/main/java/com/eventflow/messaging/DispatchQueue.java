package com.eventflow.messaging;

import com.eventflow.domain.Priority;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DispatchQueue implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(DispatchQueue.class);
    private final int capacity;
    private final SchedulingPolicy policy;
    private final Duration shutdownTimeout;
    private final ExecutorService workers;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition changed = lock.newCondition();
    private final List<Work> queue = new ArrayList<>();
    private boolean accepting = true;
    private int reserved;
    private int active;

    public DispatchQueue(int capacity, int workerCount, SchedulingPolicy policy, Duration shutdownTimeout) {
        if (capacity < 1 || workerCount < 1 || shutdownTimeout.isNegative() || shutdownTimeout.isZero()) {
            throw new IllegalArgumentException("Queue capacity, worker count, and shutdown timeout must be positive");
        }
        this.capacity = capacity;
        this.policy = policy;
        this.shutdownTimeout = shutdownTimeout;
        workers = Executors.newFixedThreadPool(workerCount, Thread.ofPlatform().name("eventflow-dispatch-", 1).factory());
        for (int i = 0; i < workerCount; i++) {
            workers.execute(this::work);
        }
    }

    public void submit(Priority priority, Supplier<Runnable> prepareAfterAdmission) {
        lock.lock();
        try {
            if (!accepting || queue.size() + reserved + active >= capacity) {
                throw new DispatchUnavailableException();
            }
            reserved++;
        } finally {
            lock.unlock();
        }

        Runnable task = null;
        try {
            task = java.util.Objects.requireNonNull(prepareAfterAdmission.get());
        } finally {
            lock.lock();
            try {
                reserved--;
                if (task != null) {
                    queue.add(new Work(priority, System.nanoTime(), task));
                }
                changed.signalAll();
            } finally {
                lock.unlock();
            }
        }
    }

    public int queueDepth() {
        lock.lock();
        try {
            return queue.size();
        } finally {
            lock.unlock();
        }
    }

    public int activeWorkers() {
        lock.lock();
        try {
            return active;
        } finally {
            lock.unlock();
        }
    }

    public int capacity() {
        return capacity;
    }

    public boolean isAccepting() {
        lock.lock();
        try {
            return accepting && !workers.isShutdown();
        } finally {
            lock.unlock();
        }
    }

    private Work take() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (queue.isEmpty()) {
                if (!accepting && reserved == 0) {
                    return null;
                }
                changed.await();
            }

            long now = System.nanoTime();
            int selected = 0;
            int highest = Integer.MIN_VALUE;
            for (int index = 0; index < queue.size(); index++) {
                Work work = queue.get(index);
                int rank = policy.rank(work.priority(), now - work.enqueuedNanos());
                if (rank > highest) {
                    highest = rank;
                    selected = index;
                }
            }
            active++;
            return queue.remove(selected);
        } finally {
            lock.unlock();
        }
    }

    private void work() {
        try {
            Work work;
            while ((work = take()) != null) {
                try {
                    work.action().run();
                } catch (RuntimeException exception) {
                    LOG.error("Dispatch task failed", exception);
                } finally {
                    lock.lock();
                    try {
                        active--;
                    } finally {
                        lock.unlock();
                    }
                }
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        lock.lock();
        try {
            accepting = false;
            changed.signalAll();
        } finally {
            lock.unlock();
        }

        workers.shutdown();
        try {
            if (!workers.awaitTermination(shutdownTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
                LOG.warn("Dispatch workers exceeded the shutdown deadline");
                workers.shutdownNow();
            }
        } catch (InterruptedException exception) {
            workers.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private record Work(Priority priority, long enqueuedNanos, Runnable action) {}
}
