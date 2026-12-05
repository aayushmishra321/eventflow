package com.eventflow.config;

import com.eventflow.messaging.DispatchQueue;
import com.eventflow.messaging.SchedulingPolicy;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;

@Configuration
public class DispatchConfig {
    @Bean
    @DependsOn({"emailExecutor", "webhookExecutor"})
    DispatchQueue dispatchQueue(MeterRegistry registry,
            @Value("${eventflow.dispatch.capacity:256}") int capacity,
            @Value("${eventflow.dispatch.workers:2}") int workers,
            @Value("${eventflow.dispatch.policy:aging-priority}") String name,
            @Value("${eventflow.dispatch.aging:5s}") Duration aging,
            @Value("${eventflow.dispatch.shutdown-timeout:20s}") Duration shutdownTimeout) {
        SchedulingPolicy policy = switch (name) {
            case "fifo" -> SchedulingPolicy.fifo();
            case "aging-priority" -> SchedulingPolicy.agingPriority(aging);
            default -> throw new IllegalArgumentException("Unknown dispatch policy: " + name);
        };
        var queue = new DispatchQueue(capacity, workers, policy, shutdownTimeout);
        Gauge.builder("eventflow.dispatch.queue.depth", queue, DispatchQueue::queueDepth).register(registry);
        Gauge.builder("eventflow.dispatch.workers.active", queue, DispatchQueue::activeWorkers).register(registry);
        Gauge.builder("eventflow.dispatch.capacity", () -> capacity).register(registry);
        return queue;
    }
}
