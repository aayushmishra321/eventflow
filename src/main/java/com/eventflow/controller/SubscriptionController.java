package com.eventflow.controller;

import com.eventflow.domain.Subscription;
import com.eventflow.dto.request.SubscribeRequest;
import com.eventflow.service.SubscriptionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/topics/{topicId}/subscriptions")
public class SubscriptionController {
    private final SubscriptionService subscriptions;

    public SubscriptionController(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Subscription subscribeToTopic(@PathVariable String topicId, @Valid @RequestBody SubscribeRequest request) {
        return subscriptions.subscribeToTopic(topicId, request.subscriberId());
    }

    @DeleteMapping("/{subscriberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribeFromTopic(@PathVariable String topicId, @PathVariable String subscriberId) {
        subscriptions.unsubscribeFromTopic(topicId, subscriberId);
    }
}
