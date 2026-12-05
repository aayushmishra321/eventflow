package com.eventflow.service;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class WebhookDeliveryWorker extends OutboundDeliveryWorker {
    public WebhookDeliveryWorker(MessageDeliveryRepository deliveries, MessageRepository messages,
            WebhookTransport transport, @Qualifier("webhookExecutor") Executor executor,
            @Qualifier("webhookRetryPolicy") RetryPolicy retryPolicy, Clock clock,
            @Value("${eventflow.webhook.lease:2m}") Duration lease) {
        super(DeliveryChannel.WEBHOOK, deliveries, messages, transport::send, executor, retryPolicy, clock, lease);
    }

    @Scheduled(fixedDelayString = "${eventflow.webhook.poll-interval:1s}")
    public void recoverDueWebhooks() {
        recover();
    }
}
