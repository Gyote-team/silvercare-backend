package com.gyote.silvercare.timeline.api.dto.response;

import com.gyote.silvercare.timeline.domain.TimelineItemType;

import java.util.UUID;

/** 항목에서 상세 화면으로 가는 경로와 돌아올 위치입니다. */
public record TimelineRouteResponseDto(
        TimelineItemType itemType,
        UUID itemId,
        UUID visitId,
        String route,
        ReturnContext returnContext
) {
    /** 상세 화면에서 돌아올 목록 위치입니다. */
    public record ReturnContext(UUID visitId, String cursor) {
    }
}
