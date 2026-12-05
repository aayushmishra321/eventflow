package com.eventflow.service;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.Message;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.domain.MessageDelivery.DeliveryAttempt;
import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BiConsumer;

abstract class OutboundDeliveryWorker implements DeliveryWorker {
    private final DeliveryChannel channel;
    private final MessageDeliveryRepository deliveries;
    private final MessageRepository messages;
    private final BiConsumer<DeliveryAttempt, Message> transport;
    private final Executor executor;
    private final RetryPolicy retryPolicy;
    private final Clock clock;
    private final long leaseMillis;
    private final Set<String> queued = ConcurrentHashMap.newKeySet();

    OutboundDeliveryWorker(DeliveryChannel channel, MessageDeliveryRepository deliveries, MessageRepository messages,
            BiConsumer<DeliveryAttempt, Message> transport, Executor executor, RetryPolicy retryPolicy, Clock clock,
            Duration lease) {
        if (lease.toMillis() < 1) {
            throw new IllegalArgumentException("Outbound lease must be positive");
        }
        this.channel = channel;
        this.deliveries = deliveries;
        this.messages = messages;
        this.transport = transport;
        this.executor = executor;
        this.retryPolicy = retryPolicy;
        this.clock = clock;
        this.leaseMillis = lease.toMillis();
    }

    @Override
    public DeliveryChannel channel() {
        return channel;
    }

    @Override
    public void dispatch(Message message, MessageDelivery delivery) {
        enqueue(delivery.getId());
    }

    void recover() {
        for (String id : deliveries.findDueOutboundIds(channel, clock.millis(), 128)) {
            enqueue(id);
        }
    }

    private void enqueue(String id) {
        if (!queued.add(id)) {
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    long now = clock.millis();
                    deliveries.claim(id, channel, now, now + leaseMillis, retryPolicy.maxAttempts()).ifPresent(this::send);
                } finally {
                    queued.remove(id);
                }
            });
        } catch (RejectedExecutionException exception) {
            queued.remove(id);
        }
    }

    private void send(DeliveryAttempt attempt) {
        var message = messages.findById(attempt.messageId());
        if (message.isEmpty() || message.get().isExpired(clock.millis())) {
            deliveries.finishAttempt(attempt, DeliveryStatus.DEAD_LETTER, 0, "Missing or expired message");
            return;
        }

        try {
            transport.accept(attempt, message.get());
        } catch (TransportFailure failure) {
            if (failure.permanent() || attempt.number() >= retryPolicy.maxAttempts()) {
                deliveries.finishAttempt(attempt, DeliveryStatus.DEAD_LETTER, 0, failure.getMessage());
            } else {
                long next = clock.millis() + retryPolicy.delayMillis(attempt.number());
                deliveries.finishAttempt(attempt, DeliveryStatus.RETRYING, next, failure.getMessage());
            }
            return;
        }
        deliveries.finishAttempt(attempt, DeliveryStatus.DELIVERED, 0, null);
    }
}
