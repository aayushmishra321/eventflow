package com.eventflow.controller;

import com.eventflow.service.MessageService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/messages")
public class MessageController {
    private final MessageService messages;

    public MessageController(MessageService messages) {
        this.messages = messages;
    }

    @PutMapping("/{messageId}/acknowledgements/{subscriberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acknowledgeMessage(@PathVariable String messageId, @PathVariable String subscriberId) {
        messages.acknowledgeMessage(messageId, subscriberId);
    }
}
