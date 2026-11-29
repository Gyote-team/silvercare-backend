package com.gyote.silvercare.ai_operation.query.model;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

/** 재시도 요청 결과입니다. 같은 idempotencyKey면 기존 실행을 돌려줍니다. */
public record AiOperationRetryView(
        String requestId,
        int executionNo,
        AiJobStatus jobStatus,
        ResultStatus resultStatus,
        String statusUrl
) {
}
