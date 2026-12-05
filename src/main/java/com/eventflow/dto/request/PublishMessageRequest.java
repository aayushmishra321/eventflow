package com.eventflow.dto.request;

import com.eventflow.domain.Priority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PublishMessageRequest(@NotBlank @Size(max = 10000) String content, Priority priority) {}
