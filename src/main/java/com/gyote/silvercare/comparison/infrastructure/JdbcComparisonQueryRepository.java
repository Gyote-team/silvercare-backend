package com.gyote.silvercare.comparison.infrastructure;

import com.gyote.silvercare.comparison.query.model.ComparableVisitRow;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * JPA로 표현하기 번거로운 비교 조회를 담당합니다.
 *
 * <p>비교 가능한 방문 목록은 문서·분석·추출 항목을 모두 거쳐야 하고, excluded_reasons는
 * JSONB라서 엔티티에 매핑하지 않고 여기서 텍스트로 읽습니다.
 */
@Repository
public class JdbcComparisonQueryRepository {

    /**
     * 검사 수치 항목이 있는 방문만 고릅니다. 문서마다 최신 성공 분석 한 건만 보므로,
     * 재분석 전 항목이 개수에 섞이지 않습니다.
     */
    private static final String COMPARABLE_VISITS = """
SELECT v.id AS visit_id, v.visited_on AS visited_on, v.hospital_name AS hospital_name,
       v.department AS department, count(ei.id) AS comparable_test_count
FROM visits v
JOIN documents d ON d.visit_id = v.id AND d.deleted_at IS NULL
                AND d.status IN ('READY', 'NEEDS_REVIEW')
JOIN document_analyses a ON a.document_id = d.id AND a.status = 'SUCCEEDED'
                AND a.id = (SELECT latest.id FROM document_analyses latest
                             WHERE latest.document_id = d.id AND latest.status = 'SUCCEEDED'
                             ORDER BY latest.created_at DESC, latest.id DESC LIMIT 1)
JOIN extracted_items ei ON ei.analysis_id = a.id AND ei.item_type = 'LAB_VALUE'
WHERE v.patient_id = :patientId
  AND v.deleted_at IS NULL
  AND v.status <> 'CANCELED'
  AND v.id <> :excludedVisitId
GROUP BY v.id, v.visited_on, v.hospital_name, v.department
ORDER BY v.visited_on DESC, v.id DESC
""";

    /** 방문에서 비교에 쓸 수 있는 문서만 고릅니다. AI에 넘길 문서 범위입니다. */
    private static final String USABLE_DOCUMENTS = """
SELECT d.id AS document_id
FROM documents d
WHERE d.visit_id = :visitId
  AND d.deleted_at IS NULL
  AND d.status IN ('READY', 'NEEDS_REVIEW')
  AND EXISTS (SELECT 1 FROM document_analyses a
               WHERE a.document_id = d.id AND a.status = 'SUCCEEDED')
ORDER BY d.created_at, d.id
""";

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcComparisonQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 현재 방문을 제외하고, 비교할 검사 항목이 있는 방문만 최신순으로 반환합니다. */
    public List<ComparableVisitRow> findComparableVisits(UUID patientId, UUID excludedVisitId) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("patientId", patientId)
                .addValue("excludedVisitId", excludedVisitId);
        return jdbc.query(COMPARABLE_VISITS, parameters, (row, index) -> new ComparableVisitRow(
                row.getObject("visit_id", UUID.class),
                row.getObject("visited_on", LocalDate.class),
                row.getString("hospital_name"),
                row.getString("department"),
                row.getInt("comparable_test_count")
        ));
    }

    /** 비교에 쓸 수 있는 문서 ID를 반환합니다. 분석이 끝나지 않은 문서는 제외합니다. */
    public List<UUID> findUsableDocumentIds(UUID visitId) {
        return jdbc.queryForList(
                USABLE_DOCUMENTS,
                new MapSqlParameterSource("visitId", visitId),
                UUID.class
        );
    }

}
