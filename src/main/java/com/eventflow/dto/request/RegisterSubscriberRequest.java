package com.eventflow.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterSubscriberRequest(@NotBlank @Email @Size(max = 254) String email) {}
