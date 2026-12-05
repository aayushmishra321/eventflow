package com.eventflow.service;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.Message;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.domain.Subscription;
import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicationStore {
    private final MessageRepository messages;
    private final MessageDeliveryRepository deliveries;

    public PublicationStore(MessageRepository messages, MessageDeliveryRepository deliveries) {
        this.messages = messages;
        this.deliveries = deliveries;
    }

    public Optional<Message> findByIdempotencyKey(String topicId, String key) {
        return messages.findByIdempotencyKey(topicId, key);
    }

    @Transactional
    public List<MessageDelivery> save(Message message, List<Subscription> recipients) {
        messages.save(message);
        return recipients.stream().flatMap(subscription ->
                subscription.deliveryChannels().stream()
                        .map(channel -> saveDelivery(message, subscription, channel))).toList();
    }

    private MessageDelivery saveDelivery(Message message, Subscription subscription, DeliveryChannel channel) {
        return deliveries.save(new MessageDelivery(
                UUID.randomUUID().toString(), message.getId(), subscription.getSubscriberId(), subscription.getId(),
                channel, DeliveryStatus.PENDING, message.getTimestamp(), null));
    }
}
