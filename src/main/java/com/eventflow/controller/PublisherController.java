package com.eventflow.controller;

import com.eventflow.dto.request.PublishMessageRequest;
import com.eventflow.dto.response.MessageResponse;
import com.eventflow.service.PublisherService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/topics/{topicId}/messages")
public class PublisherController {
    private final PublisherService publisher;

    public PublisherController(PublisherService publisher) {
        this.publisher = publisher;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse publishMessage(@PathVariable String topicId, @Valid @RequestBody PublishMessageRequest request) {
        return MessageResponse.from(publisher.publishMessage(topicId, request.content(), request.priority()));
    }
}
