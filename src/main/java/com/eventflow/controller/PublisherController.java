package com.eventflow.controller;

import com.eventflow.dto.request.PublishMessageRequest;
import com.eventflow.dto.response.MessageResponse;
import com.eventflow.service.PublisherService;
import com.eventflow.security.ResourceAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/topics/{topicId}/messages")
public class PublisherController {
    private final PublisherService publisher;
    private final ResourceAccess access;

    public PublisherController(PublisherService publisher, ResourceAccess access) {
        this.publisher = publisher;
        this.access = access;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse publishMessage(@PathVariable String topicId, @Valid @RequestBody PublishMessageRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false)
            @Pattern(regexp = "[A-Za-z0-9._:-]{1,128}") String idempotencyKey, Principal principal) {
        access.requireTopicOwner(principal, topicId);
        return MessageResponse.from(publisher.publishMessage(topicId, request.content(), request.priority(),
                idempotencyKey, request.ttlSeconds(), request.correlationId()));
    }
}
