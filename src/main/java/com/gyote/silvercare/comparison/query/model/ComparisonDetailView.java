package com.gyote.silvercare.comparison.query.model;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

import java.util.List;
import java.util.UUID;

/** 비교 결과 상세입니다. */
public record ComparisonDetailView(
        UUID comparisonId,
        UUID currentVisitId,
        UUID previousVisitId,
        AiJobStatus jobStatus,
        ResultStatus resultStatus,
        List<ComparisonItemView> items
) {
}
