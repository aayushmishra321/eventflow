package com.eventflow.controller;

import com.eventflow.dto.request.CreateTopicRequest;
import com.eventflow.dto.response.TopicResponse;
import com.eventflow.service.TopicService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/topics")
public class TopicController {
    private final TopicService topics;

    public TopicController(TopicService topics) {
        this.topics = topics;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TopicResponse createTopic(@Valid @RequestBody CreateTopicRequest request) {
        return TopicResponse.from(topics.createTopic(request.name().trim()));
    }

    @GetMapping
    public List<TopicResponse> getAllTopics() {
        return topics.getAllTopics().stream().map(TopicResponse::from).toList();
    }

    @DeleteMapping("/{topicId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivateTopic(@PathVariable String topicId) {
        topics.deactivateTopic(topicId);
    }
}
