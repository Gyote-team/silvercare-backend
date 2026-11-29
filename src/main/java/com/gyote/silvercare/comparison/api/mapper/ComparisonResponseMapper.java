package com.gyote.silvercare.comparison.api.mapper;

import com.gyote.silvercare.comparison.api.dto.response.ComparableVisitPageResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparableVisitResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonCitationPairResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonCitationResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonCitationsResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonDetailResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonItemResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonRequestResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonStatusResponseDto;
import com.gyote.silvercare.comparison.query.model.ComparableVisitRow;
import com.gyote.silvercare.comparison.query.model.ComparisonCitationPairView;
import com.gyote.silvercare.comparison.query.model.ComparisonCitationView;
import com.gyote.silvercare.comparison.query.model.ComparisonDetailView;
import com.gyote.silvercare.comparison.query.model.ComparisonItemView;
import com.gyote.silvercare.comparison.query.model.ComparisonRequestView;
import com.gyote.silvercare.comparison.query.model.ComparisonStatusView;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** 조회 모델을 API 응답으로 변환합니다. */
@Component
public class ComparisonResponseMapper {

    /** 비교 요청 등록 결과를 응답으로 변환합니다. */
    public ComparisonRequestResponseDto toResponse(ComparisonRequestView view) {
        return new ComparisonRequestResponseDto(
                view.requestId(),
                view.comparisonId(),
                view.jobStatus(),
                view.resultStatus(),
                view.statusUrl()
        );
    }

    /** 비교 가능 방문 목록을 응답으로 변환합니다. */
    public ComparableVisitPageResponseDto toResponse(List<ComparableVisitRow> rows) {
        List<ComparableVisitResponseDto> items = rows.stream()
                .map(row -> new ComparableVisitResponseDto(
                        row.visitId(),
                        row.visitedOn(),
                        row.hospitalName(),
                        row.department(),
                        row.comparableTestCount()))
                .toList();
        return new ComparableVisitPageResponseDto(items, items.size());
    }

    /** 비교 처리 상태를 응답으로 변환합니다. */
    public ComparisonStatusResponseDto toResponse(ComparisonStatusView view) {
        return new ComparisonStatusResponseDto(
                view.comparisonId(),
                view.jobStatus(),
                view.resultStatus(),
                view.excludedItemCount(),
                view.excludedReasons(),
                view.detailUrl(),
                view.retryable()
        );
    }

    /** 비교 결과 상세를 응답으로 변환합니다. */
    public ComparisonDetailResponseDto toResponse(ComparisonDetailView view) {
        return new ComparisonDetailResponseDto(
                view.comparisonId(),
                view.currentVisitId(),
                view.previousVisitId(),
                view.jobStatus(),
                view.resultStatus(),
                view.items().stream().map(ComparisonResponseMapper::toItemResponse).toList()
        );
    }

    /** 원문 근거 목록을 응답으로 변환합니다. */
    public ComparisonCitationsResponseDto toCitationsResponse(
            UUID comparisonId, List<ComparisonCitationPairView> pairs
    ) {
        return new ComparisonCitationsResponseDto(
                comparisonId,
                pairs.stream()
                        .map(pair -> new ComparisonCitationPairResponseDto(
                                pair.itemId(),
                                toCitationResponse(pair.previous()),
                                toCitationResponse(pair.current())))
                        .toList()
        );
    }

    private static ComparisonItemResponseDto toItemResponse(ComparisonItemView view) {
        return new ComparisonItemResponseDto(
                view.itemId(),
                view.testName(),
                view.previousValue(),
                view.currentValue(),
                view.unit(),
                view.difference(),
                view.changeType(),
                view.matchStatus(),
                view.matchConfidence(),
                view.unitStatus(),
                view.notComparableReason(),
                view.previousCitationId(),
                view.currentCitationId()
        );
    }

    private static ComparisonCitationResponseDto toCitationResponse(ComparisonCitationView view) {
        if (view == null) {
            return null;
        }
        return new ComparisonCitationResponseDto(
                view.citationId(),
                view.documentId(),
                view.pageNo(),
                view.sourceText()
        );
    }
}
