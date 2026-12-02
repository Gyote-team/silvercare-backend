package com.gyote.silvercare.ai_result.domain.repository;

import com.gyote.silvercare.ai_result.domain.entity.AiResultDocument;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ResultDocumentEvidenceRepository extends Repository<AiResultDocument, UUID> {

    /** 선택한 문서에서 가장 최근에 성공한 분석의 원문 근거를 조회한다. */
    @Query(value = """
            WITH ranked_evidence AS (
                SELECT CAST(ei.id AS VARCHAR) AS "itemId", CAST(d.id AS VARCHAR) AS "documentId",
                       dp.page_no AS "pageNo", ei.item_type AS "itemType", ei.normalized_name AS "label", ei.raw_value AS "rawValue",
                       ei.unit AS "unit", ei.reference_range AS "referenceRange", ei.source_text AS "sourceText",
                       ROW_NUMBER() OVER (PARTITION BY d.id ORDER BY ei.created_at DESC, ei.id DESC) AS item_rank,
                       d.created_at AS document_created_at
                FROM documents d
                JOIN document_analyses da ON da.id = (
                    SELECT latest.id
                    FROM document_analyses latest
                    WHERE latest.document_id = d.id
                      AND latest.status = 'SUCCEEDED'
                    ORDER BY latest.created_at DESC, latest.id DESC
                    LIMIT 1
                )
                JOIN extracted_items ei ON ei.analysis_id = da.id
                LEFT JOIN document_pages dp ON dp.id = ei.page_id
                WHERE d.patient_id = :patientId
                  AND d.id IN (:documentIds)
                  AND d.deleted_at IS NULL
            )
            SELECT "itemId", "documentId", "pageNo", "itemType", "label", "rawValue", "unit",
                   "referenceRange", "sourceText"
            FROM ranked_evidence
            ORDER BY CASE WHEN :medicationFirst AND "itemType" = 'MEDICATION' THEN 0 ELSE 1 END,
                     item_rank, document_created_at DESC, "documentId" DESC
            LIMIT 24
            """, nativeQuery = true)
    List<EvidenceRow> findEvidence(@Param("patientId") UUID patientId, @Param("documentIds") List<UUID> documentIds,
                                   @Param("medicationFirst") boolean medicationFirst);

    interface EvidenceRow {
        /** 추출 항목 식별자를 반환한다. */
        String getItemId();

        /** 근거가 포함된 문서 식별자를 반환한다. */
        String getDocumentId();

        /** 근거가 위치한 문서 페이지 번호를 반환한다. */
        Integer getPageNo();

        /** 추출 항목의 원래 분류다. 복약 질문은 MEDICATION 근거만 답변에 사용한다. */
        String getItemType();

        /** 추출 항목의 정규화된 이름을 반환한다. */
        String getLabel();

        /** 추출 항목의 원본 값을 반환한다. */
        String getRawValue();

        /** 추출 값의 단위를 반환한다. */
        String getUnit();

        /** 추출 값의 참고 범위를 반환한다. */
        String getReferenceRange();

        /** AI 답변 근거로 사용할 원문을 반환한다. */
        String getSourceText();
    }
}
