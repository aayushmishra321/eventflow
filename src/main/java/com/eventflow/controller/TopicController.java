package com.eventflow.controller;

import com.eventflow.dto.request.CreateTopicRequest;
import com.eventflow.dto.response.TopicResponse;
import com.eventflow.service.TopicService;
import com.eventflow.security.ResourceAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/topics")
public class TopicController {
    private final TopicService topics;
    private final ResourceAccess access;

    public TopicController(TopicService topics, ResourceAccess access) {
        this.topics = topics;
        this.access = access;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TopicResponse createTopic(@Valid @RequestBody CreateTopicRequest request, Principal principal) {
        return TopicResponse.from(topics.createTopic(request.name().trim(), access.owner(principal), request.retentionSeconds()));
    }

    @GetMapping
    public List<TopicResponse> getAllTopics(@RequestParam(defaultValue = "0") @Min(0) int offset,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return topics.getTopics(offset, limit).stream().map(TopicResponse::from).toList();
    }

    @DeleteMapping("/{topicId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivateTopic(@PathVariable String topicId, Principal principal) {
        access.requireTopicOwner(principal, topicId);
        topics.deactivateTopic(topicId);
    }
}
