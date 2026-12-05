package com.eventflow.service;

import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.observer.MessageSubject;
import com.eventflow.messaging.DispatchQueue;
import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class BrokerOverview {
    private final MessageRepository messages;
    private final MessageDeliveryRepository deliveries;
    private final MessageSubject sockets;
    private final DispatchQueue queue;
    private final Clock clock;
    private final MeterRegistry metrics;
    private volatile Snapshot snapshot = new Snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false);

    public BrokerOverview(MessageRepository messages, MessageDeliveryRepository deliveries, MessageSubject sockets,
            DispatchQueue queue, Clock clock, MeterRegistry metrics) {
        this.messages = messages;
        this.deliveries = deliveries;
        this.sockets = sockets;
        this.queue = queue;
        this.clock = clock;
        this.metrics = metrics;
    }

    @PostConstruct
    void registerMeters() {
        gauge("eventflow.messages.retained", Snapshot::published);
        gauge("eventflow.deliveries.delivered", Snapshot::delivered);
        gauge("eventflow.deliveries.failed", Snapshot::deadLetters);
        gauge("eventflow.deliveries.pending", Snapshot::pending);
        gauge("eventflow.deliveries.acknowledged", Snapshot::acknowledged);
        gauge("eventflow.deliveries.retries", Snapshot::retryAttempts);
        gauge("eventflow.dead.letters", Snapshot::deadLetters);
        gauge("eventflow.sockets.active", Snapshot::activeSockets);
        gauge("eventflow.delivery.rate", Snapshot::deliveriesPerSecond);
        gauge("eventflow.delivery.latency.average.ms", Snapshot::averageLatencyMs);
        gauge("eventflow.delivery.latency.p95.ms", Snapshot::p95LatencyMs);
    }

    private void gauge(String name, ToDoubleFunction<Snapshot> read) {
        Gauge.builder(name, this, overview -> read.applyAsDouble(overview.snapshot)).register(metrics);
    }

    @Scheduled(fixedDelayString = "${eventflow.monitoring.sample-interval:2s}")
    public void refresh() {
        var counts = deliveries.countByStatus();
        List<Long> latencies = deliveries.recentLatencies(1000).stream().sorted().toList();
        double mean = latencies.stream().mapToLong(Long::longValue).average().orElse(0);
        double p95 = latencies.isEmpty() ? 0 : latencies.get((int) Math.ceil(latencies.size() * .95) - 1);
        long acknowledged = count(counts, DeliveryStatus.ACKNOWLEDGED);
        snapshot = new Snapshot(messages.count(), count(counts, DeliveryStatus.DELIVERED) + acknowledged,
                count(counts, DeliveryStatus.PENDING) + count(counts, DeliveryStatus.PROCESSING)
                        + count(counts, DeliveryStatus.RETRYING),
                acknowledged, deliveries.countRetriedAttempts(), count(counts, DeliveryStatus.DEAD_LETTER),
                sockets.onlineSubscribers().size(), queue.queueDepth(), queue.capacity(), deliveries.countCompletedSince(
                        clock.millis() - 60_000) / 60d, mean, p95, queue.isAccepting());
    }

    public Snapshot snapshot() {
        return snapshot;
    }

    private long count(Map<DeliveryStatus, Long> counts, DeliveryStatus key) {
        return counts.getOrDefault(key, 0L);
    }

    public record Snapshot(long published, long delivered, long pending, long acknowledged, long retryAttempts,
            long deadLetters, int activeSockets, int queueDepth, int queueCapacity, double deliveriesPerSecond,
            double averageLatencyMs, double p95LatencyMs, boolean workerReady) {}
}
