package com.gyote.silvercare.timeline.query.application;

import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.medical_document.query.application.CareRelationPermissionService;
import com.gyote.silvercare.timeline.domain.TimelineItemType;
import com.gyote.silvercare.timeline.error.TimelineErrorCode;
import com.gyote.silvercare.timeline.infrastructure.JdbcTimelineQueryRepository;
import com.gyote.silvercare.timeline.query.model.TimelineDocumentStatusRow;
import com.gyote.silvercare.timeline.query.model.TimelineItemOwnerRow;
import com.gyote.silvercare.timeline.query.model.TimelinePageView;
import com.gyote.silvercare.timeline.query.model.TimelineRouteView;
import com.gyote.silvercare.timeline.query.model.TimelineVisitDetailView;
import com.gyote.silvercare.timeline.query.model.TimelineVisitRow;
import com.gyote.silvercare.user.domain.User;
import com.gyote.silvercare.visit.domain.entity.Visit;
import com.gyote.silvercare.visit.domain.repository.VisitRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 방문 단위 타임라인과 문서 처리 상태, 상세 이동 경로를 조회합니다.
 *
 * <p>권한은 개인 본인 또는 ACTIVE로 연결된 보호자만 통과합니다. 묶음별 세부 권한은 현재
 * 권한 모델이 개인 단위라서 방문 권한과 같습니다.
 */
@Service
@Transactional(readOnly = true)
public class TimelineQueryService {

    private static final int MIN_SIZE = 1;
    private static final int MAX_SIZE = 50;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_CURSOR_LENGTH = 512;

    /** 항목 종류별 상세 화면 주소입니다. */
    private static final Map<TimelineItemType, String> ROUTES =
            new EnumMap<>(TimelineItemType.class);

    static {
        ROUTES.put(TimelineItemType.HEALTH_RECORD, "/health-records/");
        ROUTES.put(TimelineItemType.DOCUMENT, "/documents/");
        // 쉬운 설명은 문서 화면에서 보여주므로 문서 주소로 이동합니다.
        ROUTES.put(TimelineItemType.EXPLANATION, "/ai-documents/");
        ROUTES.put(TimelineItemType.ACTION_ITEM, "/action-items/");
        ROUTES.put(TimelineItemType.SCHEDULE, "/schedules/");
    }

    private final JdbcTimelineQueryRepository timeline;
    private final VisitRepository visits;
    private final CareRelationPermissionService permissions;

    public TimelineQueryService(
            JdbcTimelineQueryRepository timeline,
            VisitRepository visits,
            CareRelationPermissionService permissions
    ) {
        this.timeline = timeline;
        this.visits = visits;
        this.permissions = permissions;
    }

    /**
     * 방문일 최신순으로 타임라인을 반환합니다.
     *
     * <p>커서에 대상 개인을 함께 담아, 다른 개인의 커서를 넣어 넘어가는 것을 막습니다.
     */
    public TimelinePageView visits(
            User actor,
            UUID requestedPatientId,
            LocalDate from,
            LocalDate to,
            String cursor,
            Integer size
    ) {
        UUID patientId = permissions.resolveTargetPatient(actor, requestedPatientId);
        int limit = Math.max(MIN_SIZE, Math.min(size == null ? DEFAULT_SIZE : size, MAX_SIZE));
        Cursor decoded = decode(cursor, patientId);
        List<TimelineVisitRow> rows = timeline.findVisits(
                patientId, from, to, decoded.visitedOn(), decoded.visitId(), limit + 1);
        boolean hasMore = rows.size() > limit;
        List<TimelineVisitRow> shown = hasMore ? rows.subList(0, limit) : rows;
        String next = null;
        if (hasMore) {
            TimelineVisitRow last = shown.get(shown.size() - 1);
            next = encode(patientId, last.visitedOn(), last.visitId());
        }
        return new TimelinePageView(List.copyOf(shown), next);
    }

    /** 방문 상세와 하위 항목 식별자를 반환합니다. */
    public TimelineVisitDetailView visitDetail(User actor, UUID visitId) {
        Visit visit = requireVisit(actor, visitId);
        return new TimelineVisitDetailView(
                visit.getId(),
                visit.getVisitedOn(),
                visit.getHospitalName(),
                visit.getDepartment(),
                timeline.findHealthRecordIds(visitId),
                timeline.findDocumentIds(visitId),
                timeline.findExplanationIds(visitId),
                timeline.findActionItemIds(visitId),
                timeline.findScheduleIds(visitId)
        );
    }

    /** 방문의 문서 처리 상태를 반환합니다. */
    public List<TimelineDocumentStatusRow> documentStatuses(User actor, UUID visitId) {
        requireVisit(actor, visitId);
        return timeline.findDocumentStatuses(visitId);
    }

    /** 항목에서 상세 화면으로 가는 경로와 돌아올 목록 위치를 반환합니다. */
    public TimelineRouteView route(
            User actor, TimelineItemType itemType, UUID itemId, String cursor
    ) {
        TimelineItemOwnerRow owner = timeline.findItemOwner(itemType, itemId)
                .orElseThrow(() -> new BusinessException(TimelineErrorCode.ITEM_NOT_FOUND));
        if (!permissions.hasDocumentAccess(actor, owner.patientId())) {
            throw new BusinessException(TimelineErrorCode.ACCESS_DENIED);
        }
        String prefix = ROUTES.get(itemType);
        if (prefix == null || owner.routeTargetId() == null) {
            throw new BusinessException(TimelineErrorCode.ITEM_NOT_FOUND);
        }
        // 돌려받은 커서는 검증만 하고 그대로 돌려준다. 다른 개인의 커서는 받지 않는다.
        String returnCursor = cursor == null ? null
                : encodeFrom(decode(cursor, owner.patientId()), owner.patientId());
        return new TimelineRouteView(
                itemType,
                itemId,
                owner.visitId(),
                prefix + owner.routeTargetId(),
                returnCursor
        );
    }

    /** 방문을 찾고 현재 사용자의 접근 권한을 확인합니다. */
    private Visit requireVisit(User actor, UUID visitId) {
        Visit visit = visits.findByIdAndDeletedAtIsNull(visitId)
                .orElseThrow(() -> new BusinessException(TimelineErrorCode.VISIT_NOT_FOUND));
        if (!permissions.hasDocumentAccess(actor, visit.getPatientId())) {
            throw new BusinessException(TimelineErrorCode.ACCESS_DENIED);
        }
        return visit;
    }

    private static String encode(UUID patientId, LocalDate visitedOn, UUID visitId) {
        String raw = patientId + "|" + visitedOn + "|" + visitId;
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static String encodeFrom(Cursor cursor, UUID patientId) {
        if (cursor.visitedOn() == null || cursor.visitId() == null) {
            return null;
        }
        return encode(patientId, cursor.visitedOn(), cursor.visitId());
    }

    /**
     * 커서를 해독하고 현재 대상 개인과 일치하는지 확인합니다.
     *
     * <p>형식이 깨졌거나 다른 개인의 커서면 400으로 끊습니다. 조용히 무시하면 다른 사람의
     * 목록 위치로 넘어갈 수 있습니다.
     */
    private static Cursor decode(String cursor, UUID patientId) {
        if (cursor == null || cursor.isBlank()) {
            return new Cursor(null, null);
        }
        if (cursor.length() > MAX_CURSOR_LENGTH) {
            throw new BusinessException(TimelineErrorCode.INVALID_CURSOR);
        }
        try {
            String raw = new String(
                    Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|");
            if (parts.length != 3 || !patientId.equals(UUID.fromString(parts[0]))) {
                throw new BusinessException(TimelineErrorCode.INVALID_CURSOR);
            }
            return new Cursor(LocalDate.parse(parts[1]), UUID.fromString(parts[2]));
        } catch (BusinessException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new BusinessException(TimelineErrorCode.INVALID_CURSOR);
        }
    }

    /** 해독한 커서 위치입니다. 둘 다 null이면 첫 페이지입니다. */
    private record Cursor(LocalDate visitedOn, UUID visitId) {
    }
}
