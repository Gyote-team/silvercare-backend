package com.gyote.silvercare.comparison;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gyote.silvercare.care_relation.command.application.CareRelationCommandService;
import com.gyote.silvercare.comparison.domain.entity.Comparison;
import com.gyote.silvercare.comparison.domain.repository.ComparisonRepository;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

/**
 * 비교 API의 권한·검증·멱등 처리와 상태 분리 계약을 검증합니다.
 *
 * <p>테스트 환경에는 silvercare.ai 설정이 없어 AI 클라이언트 빈이 없습니다. 그래서 요청
 * 등록은 AI 연동 직전까지만 검증하고, 결과 조회는 AI가 기록한 상태를 JDBC로 재현해
 * 검증합니다.
 *
 * <p>비교 가능 방문 목록(/visits)은 extracted_items를 조회합니다. 그 테이블은 Spring
 * 엔티티가 없어 H2에 생성되지 않으므로 여기서 검증하지 않습니다. AiDocumentEvidenceRepository와
 * 같은 제약입니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ComparisonApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserAccountService accounts;
    @Autowired JwtService jwt;
    @Autowired CareRelationCommandService cares;
    @Autowired PatientRepository patients;
    @Autowired VisitRepository visits;
    @Autowired ComparisonRepository comparisons;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;

    User personal;
    User caregiver;
    User stranger;
    UUID patientId;
    String token;
    String caregiverToken;
    String strangerToken;
    UUID currentVisitId;
    UUID previousVisitId;
    final LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));

    @BeforeEach
    void setup() {
        String key = UUID.randomUUID().toString();
        personal = accounts.chooseRole(
                accounts.loginOrRegister("cmp-personal-" + key, "개인").getKakaoId(), UserRole.PATIENT);
        caregiver = accounts.chooseRole(
                accounts.loginOrRegister("cmp-caregiver-" + key, "보호자").getKakaoId(), UserRole.CAREGIVER);
        stranger = accounts.chooseRole(
                accounts.loginOrRegister("cmp-stranger-" + key, "타인").getKakaoId(), UserRole.CAREGIVER);
        patientId = patients.findByUserId(personal.getId()).orElseThrow().getId();
        token = jwt.create(personal);
        caregiverToken = jwt.create(caregiver);
        strangerToken = jwt.create(stranger);
        currentVisitId = visits.save(
                Visit.create(patientId, today, "병원", "내과", null, VisitStatus.DONE)).getId();
        previousVisitId = visits.save(Visit.create(
                patientId, today.minusMonths(1), "병원", "내과", null, VisitStatus.DONE)).getId();
    }

    String requestBody(UUID current, UUID previous, String requestId) throws Exception {
        return json.writeValueAsString(Map.of(
                "currentVisitId", current.toString(),
                "previousVisitId", previous.toString(),
                "requestId", requestId));
    }

    /** 보호자처럼 대상 개인을 함께 보내는 요청 본문입니다. */
    String requestBody(UUID current, UUID previous, String requestId, UUID targetPatientId)
            throws Exception {
        return json.writeValueAsString(Map.of(
                "patientId", targetPatientId.toString(),
                "currentVisitId", current.toString(),
                "previousVisitId", previous.toString(),
                "requestId", requestId));
    }

    /** AI가 기록하는 결과 칼럼을 JDBC로 재현합니다. 엔티티에서는 읽기 전용입니다. */
    void writeAiResult(UUID comparisonId, String resultStatus, int excluded, String reasons) {
        jdbc.update("""
                UPDATE comparisons SET job_status = 'SUCCEEDED', result_status = ?,
                       excluded_item_count = ?, excluded_reasons = ? WHERE id = ?
                """, resultStatus, excluded, reasons, comparisonId);
        em.clear();
    }

    UUID saveQueued(String requestId) {
        Comparison comparison = comparisons.save(Comparison.queued(
                requestId, patientId, personal.getId(), currentVisitId, previousVisitId, null));
        return comparison.getId();
    }

    UUID saveSucceeded(String requestId, UUID targetPatientId, UUID requesterId) {
        Comparison comparison = comparisons.save(Comparison.queued(
                requestId, targetPatientId, requesterId, currentVisitId, previousVisitId, null));
        UUID comparisonId = comparison.getId();
        writeAiResult(comparisonId, "COMPLETE", 0, "");
        return comparisonId;
    }

    @Test
    void sameVisitIsRejected() throws Exception {
        mvc.perform(post("/api/comparisons")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody(currentVisitId, currentVisitId, "cmp-same")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMPARISON_004"));
    }

    @Test
    void visitOfAnotherPatientIsRejected() throws Exception {
        UUID strangerPatient = patients.findByUserId(
                accounts.chooseRole(
                        accounts.loginOrRegister("cmp-other-" + UUID.randomUUID(), "다른개인").getKakaoId(),
                        UserRole.PATIENT).getId()).orElseThrow().getId();
        UUID foreignVisit = visits.save(Visit.create(
                strangerPatient, today, "병원", "내과", null, VisitStatus.DONE)).getId();

        mvc.perform(post("/api/comparisons")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody(currentVisitId, foreignVisit, "cmp-foreign")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMPARISON_005"));
    }

    @Test
    void missingVisitIsRejected() throws Exception {
        mvc.perform(post("/api/comparisons")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody(currentVisitId, UUID.randomUUID(), "cmp-missing")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMPARISON_003"));
    }

    @Test
    void statusSeparatesJobStatusAndResultStatus() throws Exception {
        UUID comparisonId = saveQueued("cmp-status");

        // AI가 기록하기 전에는 실행 상태만 있고 결과 완성도는 없다.
        mvc.perform(get("/api/comparisons/" + comparisonId + "/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobStatus").value("QUEUED"))
                .andExpect(jsonPath("$.resultStatus").doesNotExist())
                .andExpect(jsonPath("$.excludedReasons").isArray())
                .andExpect(jsonPath("$.excludedReasons").isEmpty());

        writeAiResult(comparisonId, "PARTIAL", 2, "UNIT_NOT_COMPARABLE,NO_COUNTERPART");

        mvc.perform(get("/api/comparisons/" + comparisonId + "/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.resultStatus").value("PARTIAL"))
                .andExpect(jsonPath("$.excludedItemCount").value(2))
                .andExpect(jsonPath("$.excludedReasons[0]").value("UNIT_NOT_COMPARABLE"))
                .andExpect(jsonPath("$.excludedReasons[1]").value("NO_COUNTERPART"));
    }

    @Test
    void duplicateRequestIdReturnsTheSameComparison() throws Exception {
        UUID existing = saveQueued("cmp-idempotent");
        writeAiResult(existing, "COMPLETE", 0, null);

        // 같은 requestId로 다시 요청하면 새 비교를 만들지 않고 기존 요청을 돌려준다.
        mvc.perform(post("/api/comparisons")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody(currentVisitId, previousVisitId, "cmp-idempotent")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comparisonId").value(existing.toString()))
                .andExpect(jsonPath("$.jobStatus").value("SUCCEEDED"));
    }

    @Test
    void caregiverWithActiveRelationCanRead() throws Exception {
        UUID comparisonId = saveQueued("cmp-caregiver");
        var relation = cares.request(caregiver, accounts.patientInviteCode(personal));
        cares.accept(personal, relation.getId());

        mvc.perform(get("/api/comparisons/" + comparisonId + "/status")
                        .header("Authorization", "Bearer " + caregiverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comparisonId").value(comparisonId.toString()));
    }

    @Test
    void unrelatedUserCannotRead() throws Exception {
        UUID comparisonId = saveQueued("cmp-stranger");

        mvc.perform(get("/api/comparisons/" + comparisonId + "/status")
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMPARISON_002"));
        mvc.perform(get("/api/comparisons/" + comparisonId)
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/comparisons/" + comparisonId + "/citations")
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownComparisonIsNotFound() throws Exception {
        mvc.perform(get("/api/comparisons/" + UUID.randomUUID() + "/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMPARISON_001"));
    }

    @Test
    void detailAndCitationsAreEmptyBeforeAiWritesItems() throws Exception {
        UUID comparisonId = saveQueued("cmp-empty");

        mvc.perform(get("/api/comparisons/" + comparisonId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.currentVisitId").value(currentVisitId.toString()))
                .andExpect(jsonPath("$.previousVisitId").value(previousVisitId.toString()));
        mvc.perform(get("/api/comparisons/" + comparisonId + "/citations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void unitNotComparableItemHidesValuesAndDifference() throws Exception {
        UUID comparisonId = saveQueued("cmp-unit");
        UUID comparable = UUID.randomUUID();
        UUID notComparable = UUID.randomUUID();
        // AI가 기록하는 항목을 JDBC로 재현한다. 단위를 맞춘 항목과 맞출 수 없는 항목을 함께 넣는다.
        jdbc.update("""
                INSERT INTO comparison_items (id, comparison_id, test_name, match_status,
                        match_confidence, unit_status, original_previous_value, original_previous_unit,
                        original_current_value, original_current_unit, comparison_value_previous,
                        comparison_value_current, comparison_unit, difference, change_type, created_at)
                VALUES (?, ?, 'HBA1C', 'MATCHED', 0.99, 'VALID', '6.2', '%', '6.5', '%',
                        6.2, 6.5, '%', 0.3, 'INCREASED', CURRENT_TIMESTAMP)
                """, comparable, comparisonId);
        jdbc.update("""
                INSERT INTO comparison_items (id, comparison_id, test_name, match_status,
                        match_confidence, unit_status, original_previous_value, original_previous_unit,
                        original_current_value, original_current_unit, not_comparable_reason, created_at)
                VALUES (?, ?, 'GLUCOSE', 'MATCHED', 0.99, 'NOT_COMPARABLE', '100', 'mg/dL',
                        '5.5', 'mmol/L', 'UNIT_NOT_COMPARABLE', CURRENT_TIMESTAMP)
                """, notComparable, comparisonId);
        em.clear();

        mvc.perform(get("/api/comparisons/" + comparisonId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                // 항목은 검사 이름 순이므로 GLUCOSE가 먼저다.
                .andExpect(jsonPath("$.items[0].testName").value("GLUCOSE"))
                .andExpect(jsonPath("$.items[0].unitStatus").value("NOT_COMPARABLE"))
                .andExpect(jsonPath("$.items[0].previousValue").doesNotExist())
                .andExpect(jsonPath("$.items[0].currentValue").doesNotExist())
                .andExpect(jsonPath("$.items[0].difference").doesNotExist())
                .andExpect(jsonPath("$.items[0].changeType").doesNotExist())
                .andExpect(jsonPath("$.items[0].notComparableReason").value("UNIT_NOT_COMPARABLE"))
                .andExpect(jsonPath("$.items[1].testName").value("HBA1C"))
                .andExpect(jsonPath("$.items[1].unitStatus").value("VALID"))
                // 정확한 수치 산술은 AI 쪽 단위 테스트가 검증한다. 여기서는 값이 내려오는지만 본다.
                .andExpect(jsonPath("$.items[1].previousValue").exists())
                .andExpect(jsonPath("$.items[1].currentValue").exists())
                .andExpect(jsonPath("$.items[1].difference").exists())
                .andExpect(jsonPath("$.items[1].unit").value("%"))
                .andExpect(jsonPath("$.items[1].changeType").value("INCREASED"));
    }

    @Test
    void responseHasNoMedicalJudgementField() throws Exception {
        UUID comparisonId = saveQueued("cmp-nojudge");

        String body = mvc.perform(get("/api/comparisons/" + comparisonId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // 정상·비정상 판단을 담는 필드가 응답 계약에 없어야 한다.
        for (String forbidden : new String[] {"abnormal", "isNormal", "interpretation", "referenceRange"}) {
            assertThat(body).doesNotContain(forbidden);
        }
    }

    @Test
    void reusedRequestIdAcrossPatientsDoesNotLeakEarlierComparison() throws Exception {
        // 보호자가 A와 연결된 동안 만든 비교를, A 관계가 끊긴 뒤 B 요청에 requestId만 실어
        // 다시 받아볼 수 없어야 한다.
        var relationA = cares.request(caregiver, accounts.patientInviteCode(personal));
        cares.accept(personal, relationA.getId());
        em.clear();

        saveSucceeded("cmp-reuse", patientId, caregiver.getId());

        mvc.perform(post("/api/comparisons")
                        .header("Authorization", "Bearer " + caregiverToken)
                        .contentType("application/json")
                        .content(requestBody(currentVisitId, previousVisitId, "cmp-reuse", patientId)))
                .andExpect(status().isOk());

        cares.revoke(personal, relationA.getId());
        User otherPersonal = accounts.chooseRole(
                accounts.loginOrRegister("cmp-other-" + UUID.randomUUID(), "다른 개인").getKakaoId(),
                UserRole.PATIENT);
        UUID otherPatientId = patients.findByUserId(otherPersonal.getId()).orElseThrow().getId();
        var relationB = cares.request(caregiver, accounts.patientInviteCode(otherPersonal));
        cares.accept(otherPersonal, relationB.getId());
        em.clear();

        mvc.perform(post("/api/comparisons")
                        .header("Authorization", "Bearer " + caregiverToken)
                        .contentType("application/json")
                        .content(requestBody(currentVisitId, previousVisitId, "cmp-reuse", otherPatientId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPARISON_007"));
    }

    @Test
    void reusedRequestIdForSamePatientStillReturnsSameComparison() throws Exception {
        // 같은 개인에 대한 같은 requestId는 그대로 멱등이어야 한다.
        UUID expectedComparisonId = saveSucceeded("cmp-idem", patientId, personal.getId());
        String first = mvc.perform(post("/api/comparisons")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody(currentVisitId, previousVisitId, "cmp-idem")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String second = mvc.perform(post("/api/comparisons")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody(currentVisitId, previousVisitId, "cmp-idem")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(json.readTree(first).get("comparisonId").asText())
                .isEqualTo(expectedComparisonId.toString());
        assertThat(json.readTree(first).get("comparisonId"))
                .isEqualTo(json.readTree(second).get("comparisonId"));
    }
}
