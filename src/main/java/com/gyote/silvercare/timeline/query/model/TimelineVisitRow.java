package com.gyote.silvercare.timeline.query.model;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

import java.time.LocalDate;
import java.util.UUID;

/** 타임라인 한 줄입니다. 화면에 필요한 개수와 최신 상태만 담습니다. */
public record TimelineVisitRow(
        UUID visitId,
        LocalDate visitedOn,
        String hospitalName,
        String department,
        int healthRecordCount,
        int documentCount,
        int documentReadyCount,
        int documentProcessingCount,
        int actionItemCount,
        int actionItemPendingCount,
        int scheduleCount,
        UUID explanationId,
        AiJobStatus explanationJobStatus,
        ResultStatus explanationResultStatus
) {
}
