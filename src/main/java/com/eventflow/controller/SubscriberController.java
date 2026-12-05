package com.eventflow.controller;

import com.eventflow.dto.request.RegisterSubscriberRequest;
import com.eventflow.dto.response.SubscriberResponse;
import com.eventflow.service.SubscriberService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/subscribers")
public class SubscriberController {
    private final SubscriberService subscribers;

    public SubscriberController(SubscriberService subscribers) {
        this.subscribers = subscribers;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SubscriberResponse registerSubscriber(@Valid @RequestBody RegisterSubscriberRequest request) {
        return SubscriberResponse.from(subscribers.registerSubscriber(request.email()));
    }

    @GetMapping("/{subscriberId}")
    public SubscriberResponse getSubscriber(@PathVariable String subscriberId) {
        return SubscriberResponse.from(subscribers.getSubscriber(subscriberId));
    }
}
