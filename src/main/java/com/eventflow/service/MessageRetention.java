package com.eventflow.service;

import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import java.time.Clock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MessageRetention {
    private final MessageRepository messages;
    private final MessageDeliveryRepository deliveries;
    private final Clock clock;

    public MessageRetention(MessageRepository messages, MessageDeliveryRepository deliveries, Clock clock) {
        this.messages = messages;
        this.deliveries = deliveries;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${eventflow.retention.poll-interval:30s}")
    @Transactional
    public void removeExpired() {
        for (String id : messages.findExpiredIds(clock.millis(), 200)) {
            deliveries.deleteByMessageId(id);
            messages.deleteById(id);
        }
    }
}
