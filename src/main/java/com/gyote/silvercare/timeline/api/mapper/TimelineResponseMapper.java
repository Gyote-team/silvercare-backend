package com.gyote.silvercare.timeline.api.mapper;

import com.gyote.silvercare.timeline.api.dto.response.TimelineDocumentStatusPageResponseDto;
import com.gyote.silvercare.timeline.api.dto.response.TimelineDocumentStatusResponseDto;
import com.gyote.silvercare.timeline.api.dto.response.TimelinePageResponseDto;
import com.gyote.silvercare.timeline.api.dto.response.TimelineRouteResponseDto;
import com.gyote.silvercare.timeline.api.dto.response.TimelineVisitDetailResponseDto;
import com.gyote.silvercare.timeline.api.dto.response.TimelineVisitResponseDto;
import com.gyote.silvercare.timeline.query.model.TimelineDocumentStatusRow;
import com.gyote.silvercare.timeline.query.model.TimelinePageView;
import com.gyote.silvercare.timeline.query.model.TimelineRouteView;
import com.gyote.silvercare.timeline.query.model.TimelineVisitDetailView;
import com.gyote.silvercare.timeline.query.model.TimelineVisitRow;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** 조회 모델을 API 응답으로 변환합니다. */
@Component
public class TimelineResponseMapper {

    /** 타임라인 목록을 응답으로 변환합니다. */
    public TimelinePageResponseDto toResponse(TimelinePageView view) {
        return new TimelinePageResponseDto(
                view.items().stream().map(TimelineResponseMapper::toVisitResponse).toList(),
                view.nextCursor()
        );
    }

    /** 방문 상세를 응답으로 변환합니다. */
    public TimelineVisitDetailResponseDto toResponse(TimelineVisitDetailView view) {
        return new TimelineVisitDetailResponseDto(
                view.visitId(),
                view.visitedOn(),
                new TimelineVisitDetailResponseDto.Hospital(
                        view.hospitalName(), view.department()),
                view.healthRecordIds(),
                view.documentIds(),
                view.explanationIds(),
                view.actionItemIds(),
                view.scheduleIds()
        );
    }

    /** 문서 처리 상태 목록을 응답으로 변환합니다. */
    public TimelineDocumentStatusPageResponseDto toResponse(
            UUID visitId, List<TimelineDocumentStatusRow> rows
    ) {
        return new TimelineDocumentStatusPageResponseDto(
                visitId,
                rows.stream()
                        .map(row -> new TimelineDocumentStatusResponseDto(
                                row.documentId(),
                                row.documentName(),
                                row.documentType(),
                                row.documentStatus(),
                                row.jobStatus(),
                                row.currentStep(),
                                row.progress(),
                                row.updatedAt(),
                                row.retryable()))
                        .toList()
        );
    }

    /** 상세 이동 정보를 응답으로 변환합니다. */
    public TimelineRouteResponseDto toResponse(TimelineRouteView view) {
        return new TimelineRouteResponseDto(
                view.itemType(),
                view.itemId(),
                view.visitId(),
                view.route(),
                new TimelineRouteResponseDto.ReturnContext(view.visitId(), view.returnCursor())
        );
    }

    private static TimelineVisitResponseDto toVisitResponse(TimelineVisitRow row) {
        return new TimelineVisitResponseDto(
                row.visitId(),
                row.visitedOn(),
                row.hospitalName(),
                row.department(),
                new TimelineVisitResponseDto.Counts(row.healthRecordCount()),
                new TimelineVisitResponseDto.DocumentCounts(
                        row.documentCount(),
                        row.documentReadyCount(),
                        row.documentProcessingCount()),
                // 설명이 없는 방문은 묶음 자체를 내려보내지 않는다.
                row.explanationId() == null ? null : new TimelineVisitResponseDto.ExplanationSummary(
                        row.explanationJobStatus(),
                        row.explanationResultStatus(),
                        row.explanationId()),
                new TimelineVisitResponseDto.ActionItemCounts(
                        row.actionItemCount(), row.actionItemPendingCount()),
                new TimelineVisitResponseDto.Counts(row.scheduleCount())
        );
    }
}
