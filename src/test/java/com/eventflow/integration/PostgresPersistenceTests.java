package com.eventflow.integration;

import static org.junit.jupiter.api.Assertions.*;

import com.eventflow.EventflowApplication;
import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.Message;
import com.eventflow.domain.Priority;
import com.eventflow.domain.Subscription;
import com.eventflow.repository.MessageDeliveryRepository;
import com.eventflow.repository.MessageRepository;
import com.eventflow.repository.SubscriptionRepository;
import com.eventflow.security.Account;
import com.eventflow.security.AuthService;
import com.eventflow.service.MessageService;
import com.eventflow.service.PublicationStore;
import com.eventflow.service.PublisherService;
import com.eventflow.service.SubscriberService;
import com.eventflow.service.SubscriptionService;
import com.eventflow.service.TopicService;
import com.eventflow.service.BrokerOverview;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Base64;
import java.security.SecureRandom;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class PostgresPersistenceTests {
    private static final String JWT_SECRET = randomKey();
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

    @Test
    void migrationsEnforceConstraintsAndDeliverySurvivesRestart() {
        String topicId;
        String subscriberId;
        String messageId;
        String refreshToken;
        try (var application = startApplication()) {
            var auth = application.getBean(AuthService.class);
            String password = UUID.randomUUID().toString();
            auth.register("persistent-auth@example.com", password, Account.Role.PUBLISHER);
            refreshToken = auth.login("persistent-auth@example.com", password).refreshToken();
            var topics = application.getBean(TopicService.class);
            topicId = topics.createTopic("Persistent topic").getId();
            subscriberId = application.getBean(SubscriberService.class).registerSubscriber("postgres@example.com").getId();
            application.getBean(SubscriptionService.class).subscribeToTopic(topicId, subscriberId);

            var duplicate = new Subscription(UUID.randomUUID().toString(), topicId, subscriberId,
                    true, System.currentTimeMillis());
            assertThrows(DataIntegrityViolationException.class,
                    () -> application.getBean(SubscriptionRepository.class).save(duplicate));

            var rollback = new Message(UUID.randomUUID().toString(), topicId, "Rollback", System.currentTimeMillis());
            assertThrows(DataIntegrityViolationException.class,
                    () -> application.getBean(PublicationStore.class).save(rollback, List.of(duplicate)));
            assertTrue(application.getBean(MessageRepository.class).findById(rollback.getId()).isEmpty());

            messageId = application.getBean(PublisherService.class)
                    .publishMessage(topicId, "Persistent message", Priority.MEDIUM, "persistent-key").getId();
            assertEquals(topicId, topics.getTopics(0, 1).getFirst().getId());
            assertEquals(DeliveryStatus.PENDING, deliveryStatus(application, messageId, subscriberId));
        }

        try (var application = startApplication()) {
            var auth = application.getBean(AuthService.class);
            assertNotEquals(refreshToken, auth.rotate(refreshToken).refreshToken());
            assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> auth.rotate(refreshToken));
            var subscribers = application.getBean(SubscriberService.class);
            var publisher = application.getBean(PublisherService.class);
            assertEquals(messageId, publisher.publishMessage(topicId, "Persistent message", null, "persistent-key").getId());
            assertThrows(IllegalStateException.class,
                    () -> publisher.publishMessage(topicId, "Different message", null, "persistent-key"));
            assertFalse(subscribers.getSubscriber(subscriberId).isOnline());
            var replay = new ArrayList<String>();
            subscribers.goOnline(subscriberId, "new-connection", message -> replay.add(message.getId()));
            assertEquals(List.of(messageId), replay);

            var messages = application.getBean(MessageService.class);
            messages.acknowledgeMessage(messageId, subscriberId);
            messages.acknowledgeMessage(messageId, subscriberId);
            assertEquals(DeliveryStatus.ACKNOWLEDGED, deliveryStatus(application, messageId, subscriberId));
            var overview = application.getBean(BrokerOverview.class);
            overview.refresh();
            assertEquals(1, overview.snapshot().published());
            assertEquals(1, overview.snapshot().acknowledged());
            assertTrue(overview.snapshot().workerReady());

            application.getBean(TopicService.class).deactivateTopic(topicId);
            assertThrows(IllegalStateException.class,
                    () -> application.getBean(PublisherService.class).publishMessage(topicId, "Inactive topic"));
        }
    }

    private ConfigurableApplicationContext startApplication() {
        return new SpringApplicationBuilder(EventflowApplication.class).profiles("postgres", "secure").run(
                "--server.port=0",
                "--EVENTFLOW_JWT_SECRET=" + JWT_SECRET,
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword());
    }

    private static String randomKey() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private DeliveryStatus deliveryStatus(ConfigurableApplicationContext app, String messageId, String subscriberId) {
        return app.getBean(MessageDeliveryRepository.class).findRealtimeDelivery(messageId, subscriberId)
                .orElseThrow().getStatus();
    }
}
