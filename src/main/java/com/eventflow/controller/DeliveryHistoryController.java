package com.eventflow.controller;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.DeliveryStatus;
import com.eventflow.domain.MessageDelivery;
import com.eventflow.repository.MessageDeliveryRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/deliveries")
public class DeliveryHistoryController {
    private final MessageDeliveryRepository deliveries;

    public DeliveryHistoryController(MessageDeliveryRepository deliveries) {
        this.deliveries = deliveries;
    }

    @GetMapping("/history")
    public List<DeliveryResponse> history(@RequestParam(required = false) String messageId,
            @RequestParam(defaultValue = "0") @Min(0) int offset,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return deliveries.findHistory(messageId, offset, limit).stream().map(DeliveryResponse::from).toList();
    }

    public record DeliveryResponse(String id, String messageId, String subscriberId, DeliveryChannel channel,
            DeliveryStatus status, int attempts, String failureReason, long createdAt, Long acknowledgedAt) {
        static DeliveryResponse from(MessageDelivery delivery) {
            return new DeliveryResponse(delivery.getId(), delivery.getMessageId(), delivery.getSubscriberId(),
                    delivery.getChannel(), delivery.getStatus(), delivery.getAttemptCount(), delivery.getFailureReason(),
                    delivery.getCreatedAt(), delivery.getAcknowledgedAt());
        }
    }
}
