package com.gyote.silvercare.timeline.api.dto.response;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

import java.time.LocalDate;
import java.util.UUID;

/** 타임라인 한 줄입니다. 각 묶음은 화면에 필요한 개수와 최신 상태만 담습니다. */
public record TimelineVisitResponseDto(
        UUID visitId,
        LocalDate visitedOn,
        String hospitalName,
        String department,
        Counts healthRecords,
        DocumentCounts documents,
        ExplanationSummary aiExplanation,
        ActionItemCounts actionItems,
        Counts schedules
) {
    /** 개수만 담는 묶음입니다. */
    public record Counts(int count) {
    }

    /** 문서 묶음입니다. 준비된 문서와 처리 중인 문서를 나눠 담습니다. */
    public record DocumentCounts(int count, int ready, int processing) {
    }

    /** 할 일 묶음입니다. 승인 대기 건수를 함께 담습니다. */
    public record ActionItemCounts(int count, int pending) {
    }

    /** 쉬운 설명 묶음입니다. 설명이 없으면 null입니다. */
    public record ExplanationSummary(
            AiJobStatus jobStatus,
            ResultStatus resultStatus,
            UUID explanationId
    ) {
    }
}
