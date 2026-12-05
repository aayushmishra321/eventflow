package com.eventflow.service;

import com.eventflow.domain.MessageDelivery;
import com.eventflow.domain.observer.MessageSubject;
import com.eventflow.messaging.DispatchQueue;
import com.eventflow.messaging.DispatchUnavailableException;
import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import java.time.Clock;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class RealtimeRecovery {
    private final MessageDeliveryRepository deliveries;
    private final MessageRepository messages;
    private final MessageSubject subject;
    private final MessageService messageService;
    private final DispatchQueue queue;
    private final Clock clock;
    private final Set<String> queued = ConcurrentHashMap.newKeySet();

    public RealtimeRecovery(MessageDeliveryRepository deliveries, MessageRepository messages, MessageSubject subject,
            MessageService messageService, DispatchQueue queue, Clock clock) {
        this.deliveries = deliveries;
        this.messages = messages;
        this.subject = subject;
        this.messageService = messageService;
        this.queue = queue;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${eventflow.realtime.poll-interval:1s}")
    public void recoverDueDeliveries() {
        var online = subject.onlineSubscribers();
        if (online.isEmpty()) {
            return;
        }
        for (MessageDelivery delivery : deliveries.findDueRealtime(online, clock.millis(), 128)) {
            if (!enqueue(delivery)) {
                return;
            }
        }
    }

    private boolean enqueue(MessageDelivery delivery) {
        String id = delivery.getId();
        if (!queued.add(id)) {
            return true;
        }
        var message = messages.findById(delivery.getMessageId());
        if (message.isEmpty()) {
            queued.remove(id);
            return true;
        }
        try {
            queue.submit(message.get().getPriority(), () -> () -> {
                try {
                    messageService.sendRealtime(message.get(), delivery);
                } finally {
                    queued.remove(id);
                }
            });
            return true;
        } catch (DispatchUnavailableException exception) {
            queued.remove(id);
            return false;
        }
    }
}
