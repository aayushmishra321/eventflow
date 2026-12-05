package com.eventflow.messaging;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.Message;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.domain.Subscriber;
import com.eventflow.repository.impl.MessageDeliveryRepositoryImpl;
import com.eventflow.repository.impl.MessageRepositoryImpl;
import com.eventflow.repository.impl.SubscriberRepositoryImpl;
import com.eventflow.service.EmailDeliveryWorker;
import com.eventflow.service.RetryPolicy;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;

class EmailDeliveryWorkerTests {
    @Test
    void retriesTemporaryFailuresWithABoundedBudgetAndAllowsManualRetry() {
        var state = new Fixture();
        var calls = new AtomicInteger();
        var worker = state.worker((recipient, message) -> {
            if (calls.incrementAndGet() <= 2) {
                throw new MailSendException("Temporary failure");
            }
        });

        when(state.clock.millis()).thenReturn(100L);
        worker.recoverDueEmails();
        assertEquals(DeliveryStatus.RETRYING, state.delivery.getStatus());
        assertTrue(state.delivery.getNextAttemptAt() > 100);
        worker.recoverDueEmails();
        assertEquals(1, calls.get());

        when(state.clock.millis()).thenReturn(state.delivery.getNextAttemptAt());
        worker.recoverDueEmails();
        assertEquals(DeliveryStatus.DEAD_LETTER, state.delivery.getStatus());
        assertEquals(2, state.delivery.getAttemptCount());
        assertEquals("MailSendException", state.delivery.getFailureReason());
        assertEquals(List.of(state.delivery), state.deliveries.findDeadLetters(0, 10));

        assertTrue(state.deliveries.requeueDeadLetter(state.delivery.getId()));
        worker.recoverDueEmails();
        assertEquals(DeliveryStatus.DELIVERED, state.delivery.getStatus());
        assertEquals(1, state.delivery.getAttemptCount());
    }

    @Test
    void permanentConfigurationFailureMovesDirectlyToDeadLetter() {
        var state = new Fixture();
        state.worker((recipient, message) -> {
            throw new MailAuthenticationException("omitted");
        }).recoverDueEmails();
        assertEquals(DeliveryStatus.DEAD_LETTER, state.delivery.getStatus());
        assertEquals(1, state.delivery.getAttemptCount());
    }

    @Test
    void olderLeaseCannotFinishAReclaimedDelivery() {
        var state = new Fixture();
        var previous = state.deliveries.claim(state.delivery.getId(), DeliveryChannel.EMAIL, 100, 200, 2).orElseThrow();
        assertTrue(state.deliveries.claim(state.delivery.getId(), DeliveryChannel.EMAIL, 199, 300, 2).isEmpty());
        var current = state.deliveries.claim(state.delivery.getId(), DeliveryChannel.EMAIL, 200, 300, 2).orElseThrow();
        state.deliveries.finishAttempt(previous, DeliveryStatus.DELIVERED, 0, null);
        assertEquals(DeliveryStatus.PROCESSING, state.delivery.getStatus());
        state.deliveries.finishAttempt(current, DeliveryStatus.DELIVERED, 0, null);
        assertEquals(DeliveryStatus.DELIVERED, state.delivery.getStatus());
    }

    private static class Fixture {
        private final MessageDeliveryRepositoryImpl deliveries = new MessageDeliveryRepositoryImpl();
        private final MessageRepositoryImpl messages = new MessageRepositoryImpl();
        private final SubscriberRepositoryImpl subscribers = new SubscriberRepositoryImpl();
        private final Clock clock = mock(Clock.class);
        private final MessageDelivery delivery;

        Fixture() {
            messages.save(new Message("message", "topic", "Hello", 0));
            subscribers.save(new Subscriber("subscriber", "subscriber@example.com", null, false, 0, 0));
            delivery = deliveries.save(new MessageDelivery("delivery", "message", "subscriber", "subscription",
                    DeliveryChannel.EMAIL, DeliveryStatus.PENDING, 0, null));
        }

        EmailDeliveryWorker worker(java.util.function.BiConsumer<String, Message> sender) {
            return new EmailDeliveryWorker(deliveries, messages, subscribers, sender, Runnable::run,
                    new RetryPolicy(2, Duration.ofMillis(10), Duration.ofSeconds(1)),
                    clock, Duration.ofSeconds(30));
        }
    }
}
