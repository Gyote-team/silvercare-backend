package com.gyote.silvercare.timeline.api.dto.response;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** 방문 상세입니다. 각 목록은 상세 화면을 열 때 쓰는 식별자입니다. */
public record TimelineVisitDetailResponseDto(
        UUID visitId,
        LocalDate visitedOn,
        Hospital hospital,
        List<UUID> healthRecordIds,
        List<UUID> documentIds,
        List<UUID> explanationIds,
        List<UUID> actionItemIds,
        List<UUID> scheduleIds
) {
    /** 병원 정보입니다. */
    public record Hospital(String name, String department) {
    }
}
