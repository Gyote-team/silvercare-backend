package com.gyote.silvercare.notification.api.dto.request;

import jakarta.validation.constraints.*;

public record WebPushUnsubscribeRequestDto(@NotBlank @Size(max = 2048) String endpoint) {}
