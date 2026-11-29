package com.gyote.silvercare.comparison.api.dto.response;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

import java.util.List;
import java.util.UUID;

/** 비교 처리 상태입니다. 실행 상태와 결과 완성도를 분리해 담습니다. */
public record ComparisonStatusResponseDto(
        UUID comparisonId,
        AiJobStatus jobStatus,
        ResultStatus resultStatus,
        int excludedItemCount,
        List<String> excludedReasons,
        String detailUrl,
        boolean retryable
) {
}
