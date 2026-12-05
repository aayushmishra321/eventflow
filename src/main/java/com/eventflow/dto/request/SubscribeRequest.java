package com.eventflow.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SubscribeRequest(@NotBlank String subscriberId,
        @Pattern(regexp = "[A-Za-z0-9._-]{1,80}") String consumerGroup,
        @Size(min = 1, max = 120) String filterContains, Boolean webhook) {}
