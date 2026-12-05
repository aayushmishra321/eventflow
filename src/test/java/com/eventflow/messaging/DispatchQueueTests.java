package com.eventflow.messaging;

import static org.junit.jupiter.api.Assertions.*;

import com.eventflow.domain.Priority;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class DispatchQueueTests {
    @Test
    void ordersWaitingTasksByPriorityAndFifoAndRejectsWithoutRunningPreparation() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var seen = new ArrayList<String>();
        try (var queue = new DispatchQueue(4, 1, SchedulingPolicy.agingPriority(Duration.ofMinutes(1)), Duration.ofSeconds(5))) {
            queue.submit(Priority.LOW, () -> () -> {
                started.countDown();
                await(release);
            });
            try {
                assertTrue(started.await(5, TimeUnit.SECONDS));
                queue.submit(Priority.LOW, () -> () -> seen.add("low"));
                queue.submit(Priority.HIGH, () -> () -> seen.add("first high"));
                queue.submit(Priority.HIGH, () -> () -> seen.add("second high"));
                assertEquals(3, queue.queueDepth());
                assertThrows(DispatchUnavailableException.class,
                        () -> queue.submit(Priority.URGENT, () -> fail("Must not persist when the queue is full")));
            } finally {
                release.countDown();
            }
        }
        assertEquals(List.of("first high", "second high", "low"), seen);
    }

    @Test
    void agingPromotesWaitingLowPriorityAndFifoIgnoresPriority() {
        var timeout = Duration.ofSeconds(5);
        var aging = SchedulingPolicy.agingPriority(timeout);
        assertTrue(aging.rank(Priority.LOW, timeout.toNanos()) > aging.rank(Priority.URGENT, 0));
        assertEquals(SchedulingPolicy.fifo().rank(Priority.LOW, 0), SchedulingPolicy.fifo().rank(Priority.HIGH, 0));
    }

    @Test
    void failedPreparationFreesTheReservation() {
        var done = new CountDownLatch(1);
        try (var queue = new DispatchQueue(1, 1, SchedulingPolicy.fifo(), Duration.ofSeconds(5))) {
            assertThrows(IllegalStateException.class, () -> queue.submit(Priority.LOW, () -> {
                throw new IllegalStateException("Preparation failed");
            }));
            queue.submit(Priority.LOW, () -> done::countDown);
        }
        assertEquals(0, done.getCount());
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for test");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
