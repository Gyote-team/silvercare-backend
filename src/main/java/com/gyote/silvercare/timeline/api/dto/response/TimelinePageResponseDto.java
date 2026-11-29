package com.gyote.silvercare.timeline.api.dto.response;

import java.util.List;

/** 타임라인 목록 한 페이지입니다. 다음 위치가 없으면 nextCursor는 null입니다. */
public record TimelinePageResponseDto(
        List<TimelineVisitResponseDto> items,
        String nextCursor
) {
}
