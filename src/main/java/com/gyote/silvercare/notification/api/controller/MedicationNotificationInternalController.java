package com.gyote.silvercare.notification.api.controller;

import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.notification.error.MedicationNotificationErrorCode;
import com.gyote.silvercare.notification.infrastructure.MedicationReminderRunner;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
public class MedicationNotificationInternalController {
    private final MedicationReminderRunner runner;
    private final String token;

    public MedicationNotificationInternalController(
            MedicationReminderRunner r,
            @Value("${silvercare.medication.internal-token:}") String t) {
        runner = r;
        token = t;
    }

    /** 별도 내부 토큰이 일치할 때만 현재 시각의 알림 생성을 요청한다. */
    @PostMapping("/internal/notifications/medication")
    public Result generate(
            @RequestHeader(value = "X-Internal-Token", defaultValue = "") String provided) {
        if (token.isBlank()
                || !MessageDigest.isEqual(
                        token.getBytes(StandardCharsets.UTF_8),
                        provided.getBytes(StandardCharsets.UTF_8)))
            throw new BusinessException(MedicationNotificationErrorCode.INTERNAL_AUTH_REQUIRED);
        return new Result(runner.run());
    }

    public record Result(int generatedCount) {}
}
