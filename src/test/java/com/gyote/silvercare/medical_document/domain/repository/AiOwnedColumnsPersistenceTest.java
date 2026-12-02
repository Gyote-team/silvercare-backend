package com.gyote.silvercare.medical_document.domain.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.gyote.silvercare.medical_document.domain.DocumentIndexStatus;
import com.gyote.silvercare.medical_document.domain.entity.MedicalDocument;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * AI 서버가 직접 기록하는 칼럼(document_type, index_status, index_error_code, analysis_result_status)을
 * Spring이 다른 필드를 바꿔 저장할 때 예전 값으로 덮어쓰지 않는지 확인합니다.
 * 엔티티를 읽은 뒤 JDBC로 값을 바꿔 AI의 동시 기록을 흉내 냅니다.
 */
@DataJpaTest
class AiOwnedColumnsPersistenceTest {

    private static final Instant NOW = Instant.parse("2026-11-28T00:00:00Z");

    @Autowired MedicalDocumentRepository documents;
    @Autowired DocumentAnalysisRepository analyses;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;

    @Test
    void deleteKeepsIndexColumnsWrittenByAi() {
        UUID documentId = insertDocument("INDEXING");
        var document = documents.findById(documentId).orElseThrow();
        jdbc.update("UPDATE documents SET index_status = 'READY', index_error_code = 'E_TEST' WHERE id = ?",
                documentId);

        document.delete(NOW);
        em.flush();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, index_status, index_error_code FROM documents WHERE id = ?", documentId);
        assertThat(row.get("status")).hasToString("DELETED");
        assertThat(row.get("index_status")).hasToString("READY");
        assertThat(row.get("index_error_code")).isEqualTo("E_TEST");
    }

    @Test
    void deleteKeepsDocumentTypeWrittenByAi() {
        UUID documentId = insertDocument(null);
        var document = documents.findById(documentId).orElseThrow();
        jdbc.update("UPDATE documents SET document_type = 'LAB_RESULT' WHERE id = ?", documentId);

        document.delete(NOW);
        em.flush();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, document_type FROM documents WHERE id = ?", documentId);
        assertThat(row.get("status")).hasToString("DELETED");
        assertThat(row.get("document_type")).hasToString("LAB_RESULT");
    }

    @Test
    void uploadInsertsUnknownDocumentType() {
        UUID documentId = UUID.randomUUID();
        documents.saveAndFlush(MedicalDocument.uploadedWithId(
                documentId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "검사.pdf",
                "documents/" + documentId, "application/pdf", 100L, null, null, null, null));

        assertThat(jdbc.queryForObject(
                "SELECT document_type FROM documents WHERE id = ?", String.class, documentId))
                .isEqualTo("UNKNOWN");
    }

    @Test
    void readsSkippedIndexStatus() {
        UUID documentId = insertDocument("SKIPPED");

        assertThat(documents.findById(documentId).orElseThrow().getIndexStatus())
                .isEqualTo(DocumentIndexStatus.SKIPPED);
    }

    @Test
    void retryAndFailKeepAnalysisResultStatusWrittenByAi() {
        UUID analysisId = insertAnalysis(insertDocument(null));

        var analysis = analyses.findById(analysisId).orElseThrow();
        jdbc.update("UPDATE document_analyses SET analysis_result_status = 'COMPLETE' WHERE id = ?", analysisId);
        analysis.recordRetry();
        em.flush();
        assertThat(analysisRow(analysisId).get("retry_count")).isEqualTo(1);
        assertThat(analysisRow(analysisId).get("analysis_result_status")).hasToString("COMPLETE");

        em.clear();
        analysis = analyses.findById(analysisId).orElseThrow();
        jdbc.update("UPDATE document_analyses SET analysis_result_status = 'PARTIAL' WHERE id = ?", analysisId);
        analysis.fail("AI_UNAVAILABLE", "ANALYSIS_REQUEST", "test", true, NOW);
        em.flush();
        assertThat(analysisRow(analysisId).get("status")).hasToString("FAILED");
        assertThat(analysisRow(analysisId).get("analysis_result_status")).hasToString("PARTIAL");
    }

    private Map<String, Object> analysisRow(UUID analysisId) {
        return jdbc.queryForMap(
                "SELECT status, retry_count, analysis_result_status FROM document_analyses WHERE id = ?",
                analysisId);
    }

    private UUID insertDocument(String indexStatus) {
        UUID id = UUID.randomUUID();
        Timestamp now = Timestamp.from(NOW);
        jdbc.update("""
                INSERT INTO documents
                    (id, patient_id, visit_id, uploader_user_id, file_name, storage_key, mime_type,
                     file_size_bytes, document_type, status, status_changed_at, created_at, updated_at,
                     index_status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "검사.pdf",
                "documents/" + id, "application/pdf", 100L, "UNKNOWN", "UPLOADED", now, now, now, indexStatus);
        return id;
    }

    private UUID insertAnalysis(UUID documentId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO document_analyses
                    (id, document_id, parser_version, status, retryable, retry_count, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, documentId, "test", "PENDING", false, 0, Timestamp.from(NOW));
        return id;
    }
}
