package com.eventflow.controller;

import com.eventflow.service.MessageService;
import com.eventflow.security.ResourceAccess;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/messages")
public class MessageController {
    private final MessageService messages;
    private final ResourceAccess access;

    public MessageController(MessageService messages, ResourceAccess access) {
        this.messages = messages;
        this.access = access;
    }

    @PutMapping("/{messageId}/acknowledgements/{subscriberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acknowledgeMessage(@PathVariable String messageId, @PathVariable String subscriberId, Principal principal) {
        access.requireSubscriber(principal, subscriberId);
        messages.acknowledgeMessage(messageId, subscriberId);
    }
}
