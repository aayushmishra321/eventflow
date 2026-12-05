package com.eventflow.dto.request;

import com.eventflow.domain.Priority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;

public record PublishMessageRequest(@NotBlank @Size(max = 10000) String content, Priority priority,
        @Min(1) @Max(31536000) Long ttlSeconds,
        @Pattern(regexp = "[A-Za-z0-9._:-]{1,128}") String correlationId) {}
