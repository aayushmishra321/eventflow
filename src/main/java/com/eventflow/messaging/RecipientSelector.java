package com.eventflow.messaging;

import com.eventflow.domain.Message;
import com.eventflow.domain.Subscription;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Comparator;

public final class RecipientSelector {
    private RecipientSelector() {}

    public static List<Subscription> select(Message message, List<Subscription> subscriptions) {
        var recipients = new ArrayList<Subscription>();
        var groups = new LinkedHashMap<String, List<Subscription>>();
        for (Subscription subscription : subscriptions) {
            String filter = subscription.getFilterContains();
            if (filter != null && !message.getContent().contains(filter)) {
                continue;
            }
            String group = subscription.getConsumerGroup();
            if (group == null) {
                recipients.add(subscription);
            } else {
                groups.computeIfAbsent(group, name -> new ArrayList<>()).add(subscription);
            }
        }
        groups.forEach((name, members) -> {
            members.sort(Comparator.comparing(Subscription::getSubscriberId));
            recipients.add(members.get(Math.floorMod((message.getId() + ":" + name).hashCode(), members.size())));
        });
        return recipients;
    }
}
