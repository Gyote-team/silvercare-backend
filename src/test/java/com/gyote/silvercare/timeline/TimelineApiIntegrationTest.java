package com.gyote.silvercare.timeline;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gyote.silvercare.care_relation.command.application.CareRelationCommandService;
import com.gyote.silvercare.global.auth.application.JwtService;
import com.gyote.silvercare.patient.domain.repository.PatientRepository;
import com.gyote.silvercare.user.command.application.UserAccountService;
import com.gyote.silvercare.user.domain.User;
import com.gyote.silvercare.user.domain.UserRole;
import com.gyote.silvercare.visit.domain.VisitStatus;
import com.gyote.silvercare.visit.domain.entity.Visit;
import com.gyote.silvercare.visit.domain.repository.VisitRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/** 타임라인 권한 분리, 묶음 집계, 문서 상태 UNKNOWN 변환, 상세 이동 경로를 검증합니다. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TimelineApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserAccountService accounts;
    @Autowired JwtService jwt;
    @Autowired CareRelationCommandService cares;
    @Autowired PatientRepository patients;
    @Autowired VisitRepository visits;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;

    User personal;
    User caregiver;
    User stranger;
    UUID patientId;
    String token;
    String caregiverToken;
    String strangerToken;
    UUID visitId;
    UUID documentId;
    final LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));

    @BeforeEach
    void setup() {
        String key = UUID.randomUUID().toString();
        personal = accounts.chooseRole(
                accounts.loginOrRegister("tl-personal-" + key, "개인").getKakaoId(), UserRole.PATIENT);
        caregiver = accounts.chooseRole(
                accounts.loginOrRegister("tl-caregiver-" + key, "보호자").getKakaoId(), UserRole.CAREGIVER);
        stranger = accounts.chooseRole(
                accounts.loginOrRegister("tl-stranger-" + key, "타인").getKakaoId(), UserRole.CAREGIVER);
        patientId = patients.findByUserId(personal.getId()).orElseThrow().getId();
        token = jwt.create(personal);
        caregiverToken = jwt.create(caregiver);
        strangerToken = jwt.create(stranger);
        visitId = visits.save(
                Visit.create(patientId, today, "서울OO병원", "내과", null, VisitStatus.DONE)).getId();
        documentId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO documents (id, visit_id, patient_id, uploader_user_id, storage_key,
                        file_name, document_type, mime_type, file_size_bytes, status,
                        status_changed_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, '혈액검사 결과지', 'LAB_RESULT', 'application/pdf', 10,
                        'READY', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, documentId, visitId, patientId, personal.getId(), "documents/" + documentId);
        em.flush();
        em.clear();
    }

    @Test
    void personalSeesOwnTimelineWithCounts() throws Exception {
        mvc.perform(get("/api/timeline").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].visitId").value(visitId.toString()))
                .andExpect(jsonPath("$.items[0].hospitalName").value("서울OO병원"))
                .andExpect(jsonPath("$.items[0].documents.count").value(1))
                .andExpect(jsonPath("$.items[0].documents.ready").value(1))
                .andExpect(jsonPath("$.items[0].documents.processing").value(0))
                .andExpect(jsonPath("$.items[0].healthRecords.count").value(0))
                // 설명이 없는 방문은 묶음 자체를 내려보내지 않는다.
                .andExpect(jsonPath("$.items[0].aiExplanation").doesNotExist())
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void canceledVisitIsExcludedFromTimeline() throws Exception {
        visits.save(Visit.create(patientId, today.minusDays(1), "취소병원", "내과", null, VisitStatus.CANCELED));
        em.flush();

        mvc.perform(get("/api/timeline").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].visitId").value(visitId.toString()));
    }

    @Test
    void caregiverWithActiveRelationSeesTimeline() throws Exception {
        var relation = cares.request(caregiver, accounts.patientInviteCode(personal));
        cares.accept(personal, relation.getId());
        em.flush();

        mvc.perform(get("/api/timeline?patientId=" + patientId)
                        .header("Authorization", "Bearer " + caregiverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].visitId").value(visitId.toString()));
    }

    @Test
    void unrelatedCaregiverCannotSeeTimeline() throws Exception {
        mvc.perform(get("/api/timeline?patientId=" + patientId)
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void caregiverWithoutPatientIdIsRejected() throws Exception {
        mvc.perform(get("/api/timeline").header("Authorization", "Bearer " + caregiverToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void visitDetailReturnsItemIds() throws Exception {
        mvc.perform(get("/api/timeline/visits/" + visitId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hospital.name").value("서울OO병원"))
                .andExpect(jsonPath("$.hospital.department").value("내과"))
                .andExpect(jsonPath("$.documentIds[0]").value(documentId.toString()))
                .andExpect(jsonPath("$.healthRecordIds").isEmpty())
                .andExpect(jsonPath("$.scheduleIds").isEmpty());
    }

    @Test
    void unknownVisitIsNotFound() throws Exception {
        mvc.perform(get("/api/timeline/visits/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TIMELINE_001"));
    }

    @Test
    void documentStatusIsReturnedWithProcessingState() throws Exception {
        mvc.perform(get("/api/timeline/visits/" + visitId + "/documents/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visitId").value(visitId.toString()))
                .andExpect(jsonPath("$.documents[0].documentId").value(documentId.toString()))
                .andExpect(jsonPath("$.documents[0].documentName").value("혈액검사 결과지"))
                .andExpect(jsonPath("$.documents[0].documentStatus").value("READY"))
                // AI 실행이 없으면 실행 상태는 비운다. 추측한 상태를 내려보내지 않는다.
                .andExpect(jsonPath("$.documents[0].jobStatus").doesNotExist())
                .andExpect(jsonPath("$.documents[0].retryable").value(false));
    }

    @Test
    void unknownStoredStatusBecomesUnknown() throws Exception {
        // 저장 상태가 아는 값이 아니면 화면에서는 UNKNOWN으로만 보여준다.
        jdbc.update("UPDATE documents SET status = 'SOMETHING_NEW' WHERE id = ?", documentId);
        em.clear();

        mvc.perform(get("/api/timeline/visits/" + visitId + "/documents/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents[0].documentStatus").value("UNKNOWN"));
    }

    @Test
    void routeReturnsDetailPathAndReturnContext() throws Exception {
        mvc.perform(get("/api/timeline/items/DOCUMENT/" + documentId + "/route")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemType").value("DOCUMENT"))
                .andExpect(jsonPath("$.visitId").value(visitId.toString()))
                .andExpect(jsonPath("$.route").value("/documents/" + documentId))
                .andExpect(jsonPath("$.returnContext.visitId").value(visitId.toString()));
    }

    @Test
    void routeOfUnknownItemIsNotFound() throws Exception {
        mvc.perform(get("/api/timeline/items/DOCUMENT/" + UUID.randomUUID() + "/route")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TIMELINE_003"));
    }

    @Test
    void routeOfAnotherPatientsItemIsForbidden() throws Exception {
        mvc.perform(get("/api/timeline/items/DOCUMENT/" + documentId + "/route")
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TIMELINE_002"));
    }

    @Test
    void brokenCursorIsRejected() throws Exception {
        mvc.perform(get("/api/timeline?cursor=not-a-cursor")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TIMELINE_004"));
    }

    @Test
    void cursorBoundToAnotherPatientIsRejected() throws Exception {
        // 다른 개인의 커서를 넣어 목록 위치를 넘겨받을 수 없어야 한다.
        String foreign = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                (UUID.randomUUID() + "|" + today + "|" + UUID.randomUUID())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mvc.perform(get("/api/timeline?cursor=" + foreign)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TIMELINE_004"));
    }
}
