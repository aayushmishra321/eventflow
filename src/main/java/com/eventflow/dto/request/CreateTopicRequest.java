package com.eventflow.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

public record CreateTopicRequest(@NotBlank @Size(max = 120) String name,
        @Min(1) @Max(31536000) Long retentionSeconds) {}
