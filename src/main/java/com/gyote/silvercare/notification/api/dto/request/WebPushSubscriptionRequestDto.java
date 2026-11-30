package com.gyote.silvercare.notification.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record WebPushSubscriptionRequestDto(
        @NotBlank @Size(max = 2048) String endpoint, @NotNull @Valid Keys keys) {
    public record Keys(
            @NotBlank @Size(max = 100) String p256dh, @NotBlank @Size(max = 30) String auth) {}
}
