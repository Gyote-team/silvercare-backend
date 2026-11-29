package com.gyote.silvercare.timeline.infrastructure;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;
import com.gyote.silvercare.timeline.domain.DocumentProcessingStatus;
import com.gyote.silvercare.timeline.domain.TimelineItemType;
import com.gyote.silvercare.timeline.query.model.TimelineDocumentStatusRow;
import com.gyote.silvercare.timeline.query.model.TimelineItemOwnerRow;
import com.gyote.silvercare.timeline.query.model.TimelineVisitRow;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 방문 단위 통합 조회를 담당합니다.
 *
 * <p>방문 하나에 건강기록·문서·설명·할 일·일정이 모두 걸려 있어 JPA 파생 쿼리로는 N+1이
 * 됩니다. 묶음별 개수를 스칼라 하위 질의로 한 번에 읽습니다.
 *
 * <p>일정은 삭제된 것과 취소된 것을 모두 제외합니다. PR #45 이후 소프트 삭제와 취소가 서로
 * 다른 데이터 형태로 남을 수 있어 두 조건을 함께 봅니다.
 */
@Repository
public class JdbcTimelineQueryRepository {

    private static final String VISIT_COUNTS = """
SELECT v.id AS visit_id, v.visited_on AS visited_on, v.hospital_name AS hospital_name,
       v.department AS department,
       (SELECT count(*) FROM health_records hr
          WHERE hr.visit_id = v.id AND hr.deleted_at IS NULL) AS health_record_count,
       (SELECT count(*) FROM documents d
          WHERE d.visit_id = v.id AND d.deleted_at IS NULL) AS document_count,
       (SELECT count(*) FROM documents d
          WHERE d.visit_id = v.id AND d.deleted_at IS NULL
            AND d.status IN ('READY', 'NEEDS_REVIEW')) AS document_ready_count,
       (SELECT count(*) FROM documents d
          WHERE d.visit_id = v.id AND d.deleted_at IS NULL
            AND d.status IN ('UPLOADED', 'PROCESSING')) AS document_processing_count,
       (SELECT count(*) FROM action_items ai WHERE ai.visit_id = v.id) AS action_item_count,
       (SELECT count(*) FROM action_items ai
          WHERE ai.visit_id = v.id AND ai.approval_status = 'PENDING') AS action_item_pending_count,
       (SELECT count(*) FROM schedules s
          JOIN action_items ai2 ON ai2.id = s.action_item_id
          WHERE ai2.visit_id = v.id AND s.deleted_at IS NULL
            AND s.status <> 'CANCELLED') AS schedule_count,
       (SELECT ae.id FROM ai_explanations ae
          JOIN documents d3 ON d3.id = ae.document_id
          WHERE d3.visit_id = v.id AND d3.deleted_at IS NULL
          ORDER BY ae.version DESC, ae.created_at DESC, ae.id DESC LIMIT 1) AS explanation_id,
       (SELECT ae.result_status FROM ai_explanations ae
          JOIN documents d3 ON d3.id = ae.document_id
          WHERE d3.visit_id = v.id AND d3.deleted_at IS NULL
          ORDER BY ae.version DESC, ae.created_at DESC, ae.id DESC LIMIT 1) AS explanation_result_status,
       (SELECT r.status FROM ai_explanations ae
          JOIN documents d3 ON d3.id = ae.document_id
          LEFT JOIN ai_runs r ON r.id = ae.ai_run_id
          WHERE d3.visit_id = v.id AND d3.deleted_at IS NULL
          ORDER BY ae.version DESC, ae.created_at DESC, ae.id DESC LIMIT 1) AS explanation_job_status
FROM visits v
WHERE v.patient_id = :patientId
  AND v.deleted_at IS NULL
  AND v.status <> 'CANCELED'
  AND (CAST(:fromDate AS date) IS NULL OR v.visited_on >= CAST(:fromDate AS date))
  AND (CAST(:toDate AS date) IS NULL OR v.visited_on <= CAST(:toDate AS date))
  AND (CAST(:beforeDate AS date) IS NULL
       OR v.visited_on < CAST(:beforeDate AS date)
       OR (v.visited_on = CAST(:beforeDate AS date)
           AND v.id < CAST(:beforeId AS uuid)))
ORDER BY v.visited_on DESC, v.id DESC
LIMIT :limit
""";

    private static final String DOCUMENT_STATUSES = """
SELECT d.id AS document_id, d.file_name AS document_name, d.document_type AS document_type,
       d.status AS document_status, d.updated_at AS updated_at,
       r.status AS job_status, r.current_step AS current_step, r.progress AS progress,
       r.retryable AS retryable
FROM documents d
LEFT JOIN document_analyses a ON a.id = (
    SELECT latest.id FROM document_analyses latest
     WHERE latest.document_id = d.id
     ORDER BY latest.created_at DESC, latest.id DESC LIMIT 1)
LEFT JOIN ai_runs r ON r.analysis_id = a.id
WHERE d.visit_id = :visitId AND d.deleted_at IS NULL
ORDER BY d.created_at, d.id
""";

    private static final String HEALTH_RECORD_IDS =
            "SELECT hr.id FROM health_records hr WHERE hr.visit_id = :visitId"
                    + " AND hr.deleted_at IS NULL ORDER BY hr.recorded_at, hr.id";
    private static final String DOCUMENT_IDS =
            "SELECT d.id FROM documents d WHERE d.visit_id = :visitId"
                    + " AND d.deleted_at IS NULL ORDER BY d.created_at, d.id";
    private static final String EXPLANATION_IDS =
            "SELECT ae.id FROM ai_explanations ae JOIN documents d ON d.id = ae.document_id"
                    + " WHERE d.visit_id = :visitId AND d.deleted_at IS NULL"
                    + " ORDER BY ae.created_at, ae.id";
    private static final String ACTION_ITEM_IDS =
            "SELECT ai.id FROM action_items ai WHERE ai.visit_id = :visitId"
                    + " ORDER BY ai.created_at, ai.id";
    private static final String SCHEDULE_IDS =
            "SELECT s.id FROM schedules s JOIN action_items ai ON ai.id = s.action_item_id"
                    + " WHERE ai.visit_id = :visitId AND s.deleted_at IS NULL"
                    + " AND s.status <> 'CANCELLED'"
                    + " ORDER BY s.starts_at, s.id";

    /** 항목 종류별 소유자 조회입니다. 상세 화면 이동 권한을 확인할 때 씁니다. */
    private static final Map<TimelineItemType, String> ITEM_OWNERS =
            new EnumMap<>(TimelineItemType.class);

    static {
        ITEM_OWNERS.put(TimelineItemType.HEALTH_RECORD,
                "SELECT hr.patient_id AS patient_id, hr.visit_id AS visit_id, hr.id AS target_id"
                        + " FROM health_records hr WHERE hr.id = :itemId AND hr.deleted_at IS NULL");
        ITEM_OWNERS.put(TimelineItemType.DOCUMENT,
                "SELECT d.patient_id AS patient_id, d.visit_id AS visit_id, d.id AS target_id"
                        + " FROM documents d WHERE d.id = :itemId AND d.deleted_at IS NULL");
        // 쉬운 설명은 문서 화면으로 이동하므로 문서 식별자를 돌려준다.
        ITEM_OWNERS.put(TimelineItemType.EXPLANATION,
                "SELECT d.patient_id AS patient_id, d.visit_id AS visit_id, d.id AS target_id"
                        + " FROM ai_explanations ae JOIN documents d ON d.id = ae.document_id"
                        + " WHERE ae.id = :itemId AND d.deleted_at IS NULL");
        ITEM_OWNERS.put(TimelineItemType.ACTION_ITEM,
                "SELECT v.patient_id AS patient_id, ai.visit_id AS visit_id, ai.id AS target_id"
                        + " FROM action_items ai JOIN visits v ON v.id = ai.visit_id"
                        + " WHERE ai.id = :itemId AND v.deleted_at IS NULL");
        ITEM_OWNERS.put(TimelineItemType.SCHEDULE,
                "SELECT s.patient_id AS patient_id, ai.visit_id AS visit_id, s.id AS target_id"
                        + " FROM schedules s LEFT JOIN action_items ai ON ai.id = s.action_item_id"
                        + " WHERE s.id = :itemId AND s.deleted_at IS NULL"
                        + " AND s.status <> 'CANCELLED'");
    }

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcTimelineQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 방문일 최신순으로 타임라인을 읽습니다.
     *
     * <p>취소된 방문은 제외합니다. 커서는 (방문일, 방문 id)이며 둘 다 있을 때만 적용됩니다.
     */
    public List<TimelineVisitRow> findVisits(
            UUID patientId,
            LocalDate from,
            LocalDate to,
            LocalDate beforeDate,
            UUID beforeId,
            int limit
    ) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("patientId", patientId)
                .addValue("fromDate", from)
                .addValue("toDate", to)
                .addValue("beforeDate", beforeDate)
                .addValue("beforeId", beforeId)
                .addValue("limit", limit);
        return jdbc.query(VISIT_COUNTS, parameters, (row, index) -> new TimelineVisitRow(
                row.getObject("visit_id", UUID.class),
                row.getObject("visited_on", LocalDate.class),
                row.getString("hospital_name"),
                row.getString("department"),
                row.getInt("health_record_count"),
                row.getInt("document_count"),
                row.getInt("document_ready_count"),
                row.getInt("document_processing_count"),
                row.getInt("action_item_count"),
                row.getInt("action_item_pending_count"),
                row.getInt("schedule_count"),
                row.getObject("explanation_id", UUID.class),
                jobStatus(row, "explanation_job_status"),
                resultStatus(row, "explanation_result_status")
        ));
    }

    /** 방문의 문서 처리 상태를 읽습니다. 알 수 없는 상태는 UNKNOWN으로 바꿉니다. */
    public List<TimelineDocumentStatusRow> findDocumentStatuses(UUID visitId) {
        MapSqlParameterSource parameters = new MapSqlParameterSource("visitId", visitId);
        return jdbc.query(DOCUMENT_STATUSES, parameters, (row, index) -> {
            Integer progress = row.getObject("progress", Integer.class);
            Boolean retryable = row.getObject("retryable", Boolean.class);
            return new TimelineDocumentStatusRow(
                    row.getObject("document_id", UUID.class),
                    row.getString("document_name"),
                    row.getString("document_type"),
                    DocumentProcessingStatus.from(row.getString("document_status")),
                    jobStatus(row, "job_status"),
                    row.getString("current_step"),
                    progress,
                    instant(row, "updated_at"),
                    retryable != null && retryable
            );
        });
    }

    /**
     * timestamptz 칼럼을 Instant로 읽습니다.
     *
     * <p>pgjdbc는 timestamptz를 Instant로 바로 변환해 주지 않아서 Timestamp로 받은 뒤
     * 바꿉니다. JdbcActionItemQueryRepository와 같은 방식입니다.
     */
    private static Instant instant(ResultSet row, String column) throws SQLException {
        Timestamp timestamp = row.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    /** 방문의 건강기록 식별자를 읽습니다. */
    public List<UUID> findHealthRecordIds(UUID visitId) {
        return ids(HEALTH_RECORD_IDS, visitId);
    }

    /** 방문의 의료문서 식별자를 읽습니다. */
    public List<UUID> findDocumentIds(UUID visitId) {
        return ids(DOCUMENT_IDS, visitId);
    }

    /** 방문의 쉬운 설명 식별자를 읽습니다. */
    public List<UUID> findExplanationIds(UUID visitId) {
        return ids(EXPLANATION_IDS, visitId);
    }

    /** 방문의 할 일 후보 식별자를 읽습니다. */
    public List<UUID> findActionItemIds(UUID visitId) {
        return ids(ACTION_ITEM_IDS, visitId);
    }

    /** 방문의 일정 식별자를 읽습니다. 취소된 일정은 제외합니다. */
    public List<UUID> findScheduleIds(UUID visitId) {
        return ids(SCHEDULE_IDS, visitId);
    }

    /** 항목의 소유 개인과 방문을 읽습니다. 없으면 비어 있습니다. */
    public Optional<TimelineItemOwnerRow> findItemOwner(TimelineItemType itemType, UUID itemId) {
        String sql = ITEM_OWNERS.get(itemType);
        if (sql == null) {
            return Optional.empty();
        }
        List<TimelineItemOwnerRow> rows = jdbc.query(
                sql,
                new MapSqlParameterSource("itemId", itemId),
                (row, index) -> new TimelineItemOwnerRow(
                        row.getObject("patient_id", UUID.class),
                        row.getObject("visit_id", UUID.class),
                        row.getObject("target_id", UUID.class)));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    private List<UUID> ids(String sql, UUID visitId) {
        return jdbc.queryForList(sql, new MapSqlParameterSource("visitId", visitId), UUID.class);
    }

    /** 저장된 값이 알고 있는 상태가 아니면 null로 둡니다. 추측한 상태를 내려보내지 않습니다. */
    private static AiJobStatus jobStatus(ResultSet row, String column) throws SQLException {
        String stored = row.getString(column);
        if (stored == null) {
            return null;
        }
        for (AiJobStatus status : AiJobStatus.values()) {
            if (status.name().equals(stored)) {
                return status;
            }
        }
        return null;
    }

    private static ResultStatus resultStatus(ResultSet row, String column) throws SQLException {
        String stored = row.getString(column);
        if (stored == null) {
            return null;
        }
        for (ResultStatus status : ResultStatus.values()) {
            if (status.name().equals(stored)) {
                return status;
            }
        }
        return null;
    }
}
