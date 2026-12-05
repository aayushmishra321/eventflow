package com.eventflow.service;

import com.eventflow.domain.Message;
import com.eventflow.domain.Priority;
import com.eventflow.domain.Subscription;
import com.eventflow.domain.Topic;
import com.eventflow.exception.TopicNotFoundException;
import com.eventflow.repository.MessageRepository;
import com.eventflow.repository.SubscriptionRepository;
import com.eventflow.repository.TopicRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PublisherService {
    private final TopicRepository topics;
    private final MessageRepository messages;
    private final SubscriptionRepository subscriptions;
    private final MessageService deliveryService;

    public PublisherService(TopicRepository topics, MessageRepository messages,
            SubscriptionRepository subscriptions, MessageService deliveryService) {
        this.topics = topics;
        this.messages = messages;
        this.subscriptions = subscriptions;
        this.deliveryService = deliveryService;
    }

    public Message publishMessage(String topicId, String content) {
        return publishMessage(topicId, content, Priority.MEDIUM);
    }

    public Message publishMessage(String topicId, String content, Priority priority) {
        synchronized (topics) {
            Topic topic = topics.findById(topicId).orElseThrow(() -> new TopicNotFoundException(topicId));
            if (!topic.isActive()) {
                throw new IllegalStateException("Topic is inactive: " + topicId);
            }

            Message message = new Message(UUID.randomUUID().toString(), topicId,
                    content, System.currentTimeMillis());
            message.setPriority(priority);
            messages.save(message);
            for (Subscription subscription : subscriptions.findByTopic(topicId)) {
                deliveryService.deliverNewMessage(topic, message, subscription.getSubscriberId());
            }
            topic.getMessageSubject().notify(message);
            return message;
        }
    }
}
