package com.eventflow.controller;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.repository.MessageDeliveryRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/deliveries/dead-letter")
public class DeadLetterController {
    private final MessageDeliveryRepository deliveries;

    public DeadLetterController(MessageDeliveryRepository deliveries) {
        this.deliveries = deliveries;
    }

    @GetMapping
    public List<DeadLetterResponse> list(@RequestParam(defaultValue = "0") @Min(0) int offset,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return deliveries.findDeadLetters(offset, limit).stream().map(DeadLetterResponse::from).toList();
    }

    @PostMapping("/{deliveryId}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void retry(@PathVariable String deliveryId) {
        if (!deliveries.requeueDeadLetter(deliveryId)) {
            throw new NoSuchElementException("Dead-letter delivery not found");
        }
    }

    public record DeadLetterResponse(String id, String messageId, String subscriberId,
            DeliveryChannel channel, int attempts, String failureReason, long createdAt) {
        static DeadLetterResponse from(MessageDelivery delivery) {
            return new DeadLetterResponse(delivery.getId(), delivery.getMessageId(), delivery.getSubscriberId(),
                    delivery.getChannel(), delivery.getAttemptCount(), delivery.getFailureReason(), delivery.getCreatedAt());
        }
    }
}
