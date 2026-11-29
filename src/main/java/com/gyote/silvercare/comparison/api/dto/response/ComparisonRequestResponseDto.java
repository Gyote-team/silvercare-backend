package com.gyote.silvercare.comparison.api.dto.response;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

import java.util.UUID;

/** 비교 요청 등록 응답입니다. */
public record ComparisonRequestResponseDto(
        String requestId,
        UUID comparisonId,
        AiJobStatus jobStatus,
        ResultStatus resultStatus,
        String statusUrl
) {
}
