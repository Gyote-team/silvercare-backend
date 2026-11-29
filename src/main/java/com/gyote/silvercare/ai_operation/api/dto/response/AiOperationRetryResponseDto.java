package com.gyote.silvercare.ai_operation.api.dto.response;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

/** AI 처리 재시도 결과입니다. */
public record AiOperationRetryResponseDto(
        String requestId,
        int executionNo,
        AiJobStatus jobStatus,
        ResultStatus resultStatus,
        String statusUrl
) {
}
