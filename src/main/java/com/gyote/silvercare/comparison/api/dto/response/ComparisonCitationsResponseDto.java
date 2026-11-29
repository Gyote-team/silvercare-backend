package com.gyote.silvercare.comparison.api.dto.response;

import java.util.List;
import java.util.UUID;

/** 비교 결과의 원문 근거 목록입니다. */
public record ComparisonCitationsResponseDto(
        UUID comparisonId,
        List<ComparisonCitationPairResponseDto> items
) {
}
