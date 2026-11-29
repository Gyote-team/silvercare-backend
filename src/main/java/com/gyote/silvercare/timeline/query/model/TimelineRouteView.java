package com.gyote.silvercare.timeline.query.model;

import com.gyote.silvercare.timeline.domain.TimelineItemType;

import java.util.UUID;

/** 항목에서 상세 화면으로 가는 경로와 돌아올 위치입니다. */
public record TimelineRouteView(
        TimelineItemType itemType,
        UUID itemId,
        UUID visitId,
        String route,
        String returnCursor
) {
}
