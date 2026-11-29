package com.gyote.silvercare.ai_operation.api.dto.response;

import com.gyote.silvercare.ai_operation.domain.OperationType;
import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

/** AI 처리 상태입니다. 내부 예외와 모델 정보는 담지 않습니다. */
public record AiOperationStatusResponseDto(
        String requestId,
        OperationType operationType,
        AiJobStatus jobStatus,
        ResultStatus resultStatus,
        String currentStep,
        Integer progress,
        String failedStep,
        String errorCode,
        boolean retryable,
        int retryCount,
        String userMessage,
        String originalResourceUrl
) {
}
