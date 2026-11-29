package com.gyote.silvercare.ai_operation.api.dto.request;

import jakarta.validation.constraints.Size;

/** AI 처리 재시도 요청입니다. 같은 idempotencyKey면 기존 실행을 반환합니다. */
public record RetryAiOperationRequestDto(
        @Size(max = 100) String idempotencyKey
) {
}
