package com.eventflow.controller;

import com.eventflow.dto.request.RegisterSubscriberRequest;
import com.eventflow.dto.response.SubscriberResponse;
import com.eventflow.service.SubscriberService;
import com.eventflow.security.ResourceAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/subscribers")
public class SubscriberController {
    private final SubscriberService subscribers;
    private final ResourceAccess access;

    public SubscriberController(SubscriberService subscribers, ResourceAccess access) {
        this.subscribers = subscribers;
        this.access = access;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SubscriberResponse registerSubscriber(@Valid @RequestBody RegisterSubscriberRequest request, Principal principal) {
        var account = access.account(principal);
        if (account == null) {
            return SubscriberResponse.from(subscribers.registerSubscriber(request.email()));
        }
        if (!account.email().equalsIgnoreCase(request.email())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Subscriber email must match the authenticated account");
        }
        return SubscriberResponse.from(subscribers.registerSubscriberForAccount(account.id(), account.email()));
    }

    @GetMapping("/{subscriberId}")
    public SubscriberResponse getSubscriber(@PathVariable String subscriberId, Principal principal) {
        access.requireSubscriber(principal, subscriberId);
        return SubscriberResponse.from(subscribers.getSubscriber(subscriberId));
    }

    @GetMapping
    public List<SubscriberResponse> list(@RequestParam(defaultValue = "0") @Min(0) int offset,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return subscribers.findPage(offset, limit).stream().map(SubscriberResponse::from).toList();
    }
}
