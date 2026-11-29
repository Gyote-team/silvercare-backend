package com.gyote.silvercare.timeline.query.model;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** 방문 상세입니다. 각 목록은 상세 화면을 열 때 쓰는 식별자입니다. */
public record TimelineVisitDetailView(
        UUID visitId,
        LocalDate visitedOn,
        String hospitalName,
        String department,
        List<UUID> healthRecordIds,
        List<UUID> documentIds,
        List<UUID> explanationIds,
        List<UUID> actionItemIds,
        List<UUID> scheduleIds
) {
}
