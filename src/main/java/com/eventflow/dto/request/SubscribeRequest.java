package com.eventflow.dto.request;

import jakarta.validation.constraints.NotBlank;

public record SubscribeRequest(@NotBlank String subscriberId) {}
