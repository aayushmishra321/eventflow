package com.eventflow.messaging;

import static org.junit.jupiter.api.Assertions.*;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.Message;
import com.eventflow.domain.Subscription;
import com.eventflow.repository.impl.MessageDeliveryRepositoryImpl;
import com.eventflow.repository.impl.MessageRepositoryImpl;
import com.eventflow.service.MessageRetention;
import com.eventflow.service.PublicationStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoutingAndRetentionTests {
    @Test
    void broadcastKeepsAllMatchesAndGroupsChooseOneEligibleMember() {
        var broadcast = subscription("broadcast", null, "build");
        var excluded = subscription("excluded", null, "release");
        var first = subscription("first", "workers", "build");
        var second = subscription("second", "workers", null);
        var selected = new HashSet<String>();
        for (int index = 0; index < 20; index++) {
            var message = new Message("id-" + index, "topic", "build passed", index);
            var result = RecipientSelector.select(message, List.of(first, excluded, second, broadcast));
            assertEquals(2, result.size());
            assertTrue(result.contains(broadcast));
            assertFalse(result.contains(excluded));
            result.stream().filter(s -> s.getConsumerGroup() != null).forEach(s -> selected.add(s.getSubscriberId()));
        }
        assertEquals(java.util.Set.of("first", "second"), selected);
    }

    @Test
    void expirationRemovesAMessageAndItsThreeOptedInDeliveries() {
        var messages = new MessageRepositoryImpl();
        var deliveries = new MessageDeliveryRepositoryImpl();
        var expired = new Message("expired", "topic", "expired", 0);
        expired.setExpiresAt(100L);
        var active = new Message("active", "topic", "stay", 0);
        active.setExpiresAt(101L);
        var subscription = subscription("subscriber", null, null);
        subscription.setWebhook(true);
        var publications = new PublicationStore(messages, deliveries);
        var records = publications.save(expired, List.of(subscription));
        publications.save(active, List.of(subscription));
        assertEquals(java.util.Set.of(DeliveryChannel.values()),
                records.stream().map(record -> record.getChannel()).collect(java.util.stream.Collectors.toSet()));

        new MessageRetention(messages, deliveries, Clock.fixed(Instant.ofEpochMilli(100L), ZoneOffset.UTC)).removeExpired();
        assertTrue(messages.findById("expired").isEmpty());
        assertTrue(deliveries.findHistory("expired", 0, 10).isEmpty());
        assertTrue(deliveries.findRealtimeDelivery("expired", "subscriber").isEmpty());
        assertTrue(messages.findById("active").isPresent());
        assertTrue(deliveries.findRealtimeDelivery("active", "subscriber").isPresent());
        assertEquals(3, deliveries.findHistory("active", 0, 10).size());
    }

    private Subscription subscription(String id, String group, String filter) {
        var subscription = new Subscription(id, "topic", id, true, 0);
        subscription.setConsumerGroup(group);
        subscription.setFilterContains(filter);
        return subscription;
    }
}
