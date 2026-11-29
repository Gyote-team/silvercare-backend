package com.gyote.silvercare.comparison.query.model;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

import java.util.UUID;

/** 비교 요청 등록 결과입니다. 같은 requestId면 기존 요청을 그대로 반환합니다. */
public record ComparisonRequestView(
        String requestId,
        UUID comparisonId,
        AiJobStatus jobStatus,
        ResultStatus resultStatus,
        String statusUrl
) {
}
