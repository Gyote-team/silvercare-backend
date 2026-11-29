package com.gyote.silvercare.comparison.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** 진료 기록 비교 요청입니다. 같은 requestId로 다시 보내면 기존 요청을 반환합니다. */
public record CreateComparisonRequestDto(
        UUID patientId,
        @NotNull UUID currentVisitId,
        @NotNull UUID previousVisitId,
        @Size(max = 200) String testItem,
        @NotBlank @Size(max = 100) String requestId
) {
}
