package com.gyote.silvercare.comparison.query.application;

import com.gyote.silvercare.comparison.domain.CitationSide;
import com.gyote.silvercare.comparison.domain.entity.Comparison;
import com.gyote.silvercare.comparison.domain.entity.ComparisonCitation;
import com.gyote.silvercare.comparison.domain.entity.ComparisonItem;
import com.gyote.silvercare.comparison.domain.repository.ComparisonCitationRepository;
import com.gyote.silvercare.comparison.domain.repository.ComparisonItemRepository;
import com.gyote.silvercare.comparison.domain.repository.ComparisonRepository;
import com.gyote.silvercare.comparison.error.ComparisonErrorCode;
import com.gyote.silvercare.comparison.infrastructure.JdbcComparisonQueryRepository;
import com.gyote.silvercare.comparison.query.model.ComparableVisitRow;
import com.gyote.silvercare.comparison.query.model.ComparisonCitationPairView;
import com.gyote.silvercare.comparison.query.model.ComparisonCitationView;
import com.gyote.silvercare.comparison.query.model.ComparisonDetailView;
import com.gyote.silvercare.comparison.query.model.ComparisonItemView;
import com.gyote.silvercare.comparison.query.model.ComparisonStatusView;
import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.medical_document.query.application.CareRelationPermissionService;
import com.gyote.silvercare.user.domain.User;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 비교 가능 방문, 처리 상태, 결과 상세, 원문 근거를 조회합니다.
 *
 * <p>단위가 검증되지 않은 항목의 변화량은 내려보내지 않고, 의학적 판단은 만들지 않습니다.
 */
@Service
@Transactional(readOnly = true)
public class ComparisonQueryService {

    private final ComparisonRepository comparisons;
    private final ComparisonItemRepository items;
    private final ComparisonCitationRepository citations;
    private final JdbcComparisonQueryRepository jdbc;
    private final CareRelationPermissionService permissions;

    public ComparisonQueryService(
            ComparisonRepository comparisons,
            ComparisonItemRepository items,
            ComparisonCitationRepository citations,
            JdbcComparisonQueryRepository jdbc,
            CareRelationPermissionService permissions
    ) {
        this.comparisons = comparisons;
        this.items = items;
        this.citations = citations;
        this.jdbc = jdbc;
        this.permissions = permissions;
    }

    /**
     * 비교할 수 있는 이전 방문 목록을 반환합니다.
     *
     * <p>비교할 검사 항목이 있는 방문만 담습니다. 없으면 빈 목록입니다.
     */
    public List<ComparableVisitRow> comparableVisits(
            User actor, UUID requestedPatientId, UUID currentVisitId
    ) {
        UUID patientId = permissions.resolveTargetPatient(actor, requestedPatientId);
        return jdbc.findComparableVisits(patientId, currentVisitId);
    }

    /** 비교 처리 상태와 제외 사유를 반환합니다. */
    public ComparisonStatusView status(User actor, UUID comparisonId) {
        Comparison comparison = require(actor, comparisonId);
        return new ComparisonStatusView(
                comparison.getId(),
                comparison.getJobStatus(),
                comparison.getResultStatus(),
                comparison.getExcludedItemCount(),
                comparison.excludedReasonCodes(),
                "/api/comparisons/" + comparisonId,
                comparison.isRetryable()
        );
    }

    /** 비교 결과 상세를 반환합니다. */
    public ComparisonDetailView detail(User actor, UUID comparisonId) {
        Comparison comparison = require(actor, comparisonId);
        List<ComparisonItem> rows = items.findByComparisonIdOrderByTestNameAscIdAsc(comparisonId);
        Map<UUID, Map<CitationSide, ComparisonCitation>> bySide = citationsByItem(rows);
        List<ComparisonItemView> views = new ArrayList<>();
        for (ComparisonItem row : rows) {
            views.add(toItemView(row, bySide.getOrDefault(row.getId(), Map.of())));
        }
        return new ComparisonDetailView(
                comparison.getId(),
                comparison.getCurrentVisitId(),
                comparison.getPreviousVisitId(),
                comparison.getJobStatus(),
                comparison.getResultStatus(),
                views
        );
    }

    /** 항목별 이전·현재 원문 근거를 반환합니다. 한쪽이 없으면 그 쪽은 null입니다. */
    public List<ComparisonCitationPairView> citations(User actor, UUID comparisonId) {
        require(actor, comparisonId);
        List<ComparisonItem> rows = items.findByComparisonIdOrderByTestNameAscIdAsc(comparisonId);
        Map<UUID, Map<CitationSide, ComparisonCitation>> bySide = citationsByItem(rows);
        List<ComparisonCitationPairView> pairs = new ArrayList<>();
        for (ComparisonItem row : rows) {
            Map<CitationSide, ComparisonCitation> sides = bySide.getOrDefault(row.getId(), Map.of());
            pairs.add(new ComparisonCitationPairView(
                    row.getId(),
                    toCitationView(sides.get(CitationSide.PREVIOUS)),
                    toCitationView(sides.get(CitationSide.CURRENT))
            ));
        }
        return pairs;
    }

    /** 비교를 찾고 현재 사용자의 열람 권한을 확인합니다. */
    private Comparison require(User actor, UUID comparisonId) {
        Comparison comparison = comparisons.findById(comparisonId)
                .orElseThrow(() -> new BusinessException(ComparisonErrorCode.NOT_FOUND));
        if (!permissions.hasDocumentAccess(actor, comparison.getPatientId())) {
            throw new BusinessException(ComparisonErrorCode.ACCESS_DENIED);
        }
        return comparison;
    }

    private Map<UUID, Map<CitationSide, ComparisonCitation>> citationsByItem(
            List<ComparisonItem> rows
    ) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        List<UUID> itemIds = rows.stream().map(ComparisonItem::getId).toList();
        Map<UUID, Map<CitationSide, ComparisonCitation>> grouped = new HashMap<>();
        for (ComparisonCitation citation
                : citations.findByComparisonItemIdInOrderByComparisonItemIdAscSideAsc(itemIds)) {
            grouped
                    .computeIfAbsent(citation.getComparisonItemId(), key -> new EnumMap<>(CitationSide.class))
                    .put(citation.getSide(), citation);
        }
        return grouped;
    }

    /**
     * 항목을 사용자 응답으로 바꿉니다.
     *
     * <p>단위가 검증되지 않은 항목은 수치와 변화량을 모두 비웁니다. 원본 값만 보고 추측한
     * 변화량을 보여주지 않기 위해서입니다.
     */
    private static ComparisonItemView toItemView(
            ComparisonItem row, Map<CitationSide, ComparisonCitation> sides
    ) {
        boolean comparable = row.hasComparableUnit();
        ComparisonCitation previous = sides.get(CitationSide.PREVIOUS);
        ComparisonCitation current = sides.get(CitationSide.CURRENT);
        return new ComparisonItemView(
                row.getId(),
                row.getTestName(),
                comparable ? row.getComparisonValuePrevious() : null,
                comparable ? row.getComparisonValueCurrent() : null,
                comparable ? row.getComparisonUnit() : null,
                comparable ? row.getDifference() : null,
                comparable ? row.getChangeType() : null,
                row.getMatchStatus(),
                row.getMatchConfidence(),
                row.getUnitStatus(),
                row.getNotComparableReason(),
                previous == null ? null : previous.getId(),
                current == null ? null : current.getId()
        );
    }

    private static ComparisonCitationView toCitationView(ComparisonCitation citation) {
        if (citation == null) {
            return null;
        }
        return new ComparisonCitationView(
                citation.getId(),
                citation.getDocumentId(),
                citation.getPageNo(),
                citation.getSourceText()
        );
    }
}
