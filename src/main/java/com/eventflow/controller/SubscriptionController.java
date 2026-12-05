package com.eventflow.controller;

import com.eventflow.dto.response.SubscriptionResponse;
import com.eventflow.dto.request.SubscribeRequest;
import com.eventflow.service.SubscriptionService;
import com.eventflow.security.ResourceAccess;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/topics/{topicId}/subscriptions")
public class SubscriptionController {
    private final SubscriptionService subscriptions;
    private final ResourceAccess access;

    public SubscriptionController(SubscriptionService subscriptions, ResourceAccess access) {
        this.subscriptions = subscriptions;
        this.access = access;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SubscriptionResponse subscribeToTopic(@PathVariable String topicId, @Valid @RequestBody SubscribeRequest request,
            Principal principal) {
        access.requireSubscriber(principal, request.subscriberId());
        return SubscriptionResponse.from(subscriptions.subscribeToTopic(topicId, request.subscriberId(),
                request.consumerGroup(), request.filterContains(), Boolean.TRUE.equals(request.webhook())));
    }

    @DeleteMapping("/{subscriberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribeFromTopic(@PathVariable String topicId, @PathVariable String subscriberId, Principal principal) {
        access.requireSubscriber(principal, subscriberId);
        subscriptions.unsubscribeFromTopic(topicId, subscriberId);
    }
}
