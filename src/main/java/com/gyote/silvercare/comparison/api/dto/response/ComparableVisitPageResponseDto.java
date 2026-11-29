package com.gyote.silvercare.comparison.api.dto.response;

import java.util.List;

/** 비교 가능 방문 목록입니다. 비교할 항목이 없으면 빈 목록입니다. */
public record ComparableVisitPageResponseDto(
        List<ComparableVisitResponseDto> items,
        int totalCount
) {
}
