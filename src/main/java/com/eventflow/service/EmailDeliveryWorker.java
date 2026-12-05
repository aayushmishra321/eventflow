package com.eventflow.service;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.Message;
import com.eventflow.domain.observer.EmailSubscriber;
import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import com.eventflow.repository.SubscriberRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class EmailDeliveryWorker extends OutboundDeliveryWorker {
    public EmailDeliveryWorker(MessageDeliveryRepository deliveries, MessageRepository messages,
            SubscriberRepository subscribers, BiConsumer<String, Message> emailSender,
            @Qualifier("emailExecutor") Executor executor, @Qualifier("emailRetryPolicy") RetryPolicy retryPolicy, Clock clock,
            @Value("${eventflow.email.lease:2m}") Duration lease) {
        super(DeliveryChannel.EMAIL, deliveries, messages, (attempt, message) -> {
            var subscriber = subscribers.findById(attempt.subscriberId())
                    .orElseThrow(() -> new TransportFailure("Missing subscriber", true));
            try {
                new EmailSubscriber(subscriber.getEmail(), emailSender).update(message);
            } catch (MailAuthenticationException | MailParseException exception) {
                throw new TransportFailure(exception.getClass().getSimpleName(), true);
            } catch (MailException exception) {
                throw new TransportFailure(exception.getClass().getSimpleName(), false);
            }
        }, executor, retryPolicy, clock, lease);
    }

    @Scheduled(fixedDelayString = "${eventflow.email.poll-interval:1s}")
    public void recoverDueEmails() {
        recover();
    }
}
