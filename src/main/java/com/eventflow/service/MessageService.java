package com.eventflow.service;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.Message;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.domain.Topic;
import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import com.eventflow.repository.TopicRepository;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class MessageService {
    private static final Logger LOG = LoggerFactory.getLogger(MessageService.class);
    private final MessageDeliveryRepository deliveries;
    private final MessageRepository messages;
    private final TopicRepository topics;

    public MessageService(MessageDeliveryRepository deliveries, MessageRepository messages, TopicRepository topics) {
        this.deliveries = deliveries;
        this.messages = messages;
        this.topics = topics;
    }

    public void acknowledgeMessage(String messageId, String subscriberId) {
        synchronized (topics) {
            MessageDelivery delivery = deliveries.findRealtimeDelivery(messageId, subscriberId)
                    .orElseThrow(() -> new NoSuchElementException("Delivery not found"));
            if (delivery.getStatus() == DeliveryStatus.PENDING) {
                throw new IllegalStateException("Message has not been delivered yet");
            }
            deliveries.updateDeliveryStatus(delivery.getId(), DeliveryStatus.ACKNOWLEDGED);
        }
    }

    void deliverNewMessage(Topic topic, Message message, String subscriberId) {
        MessageDelivery delivery = deliveries.save(new MessageDelivery(UUID.randomUUID().toString(),
                message.getId(), subscriberId, DeliveryChannel.REALTIME, DeliveryStatus.PENDING,
                message.getTimestamp(), null));
        sendRealtime(topic, message, delivery);
    }

    void replay(Topic topic, String subscriberId) {
        if (!topic.isActive()) {
            return;
        }
        for (MessageDelivery delivery : deliveries.findUnacknowledgedBySubscriber(subscriberId)) {
            messages.findById(delivery.getMessageId())
                    .filter(message -> message.getTopicId().equals(topic.getId()))
                    .ifPresent(message -> sendRealtime(topic, message, delivery));
        }
    }

    private void sendRealtime(Topic topic, Message message, MessageDelivery delivery) {
        try {
            if (topic.getMessageSubject().notifyRealtime(delivery.getSubscriberId(), message)) {
                deliveries.updateDeliveryStatus(delivery.getId(), DeliveryStatus.DELIVERED);
            }
        } catch (java.io.UncheckedIOException | IllegalStateException exception) {
            LOG.debug("Realtime send failed for delivery {}. It can be replayed on reconnect.", delivery.getId(), exception);
        }
    }
}
