package com.gyote.silvercare.ai_operation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gyote.silvercare.global.auth.application.JwtService;
import com.gyote.silvercare.care_relation.command.application.CareRelationCommandService;
import com.gyote.silvercare.patient.domain.repository.PatientRepository;
import com.gyote.silvercare.user.command.application.UserAccountService;
import com.gyote.silvercare.user.domain.User;
import com.gyote.silvercare.user.domain.UserRole;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

/**
 * AI 처리 상태 조회와 재시도 검증입니다.
 *
 * <p>테스트 환경에는 silvercare.ai 설정이 없어 재시도 클라이언트 빈이 없습니다. 그래서
 * 재시도는 검증 단계까지만 확인하고, 실제 실행 발급은 AI Backend가 담당합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AiOperationApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserAccountService accounts;
    @Autowired JwtService jwt;
    @Autowired PatientRepository patients;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired CareRelationCommandService cares;

    User personal;
    User stranger;
    UUID patientId;
    String token;
    String strangerToken;
    UUID targetId;

    @BeforeEach
    void setup() {
        String key = UUID.randomUUID().toString();
        personal = accounts.chooseRole(
                accounts.loginOrRegister("op-personal-" + key, "개인").getKakaoId(), UserRole.PATIENT);
        stranger = accounts.chooseRole(
                accounts.loginOrRegister("op-stranger-" + key, "타인").getKakaoId(), UserRole.CAREGIVER);
        patientId = patients.findByUserId(personal.getId()).orElseThrow().getId();
        token = jwt.create(personal);
        strangerToken = jwt.create(stranger);
        targetId = UUID.randomUUID();
    }

    /** AI가 기록하는 실행 행을 재현합니다. Spring은 이 테이블에 쓰지 않습니다. */
    void writeExecution(
            String requestId, int executionNo, String jobStatus, String errorCode,
            String failedStep, boolean retryable, String idempotencyKey
    ) {
        writeExecutionFor(personal.getId(), patientId, requestId, executionNo,
                jobStatus, errorCode, failedStep, retryable, idempotencyKey);
    }

    void writeExecutionFor(
            UUID requester, UUID patient, String requestId, int executionNo,
            String jobStatus, String errorCode, String failedStep,
            boolean retryable, String idempotencyKey
    ) {
        jdbc.update("""
                INSERT INTO ai_operation_executions (id, request_id, execution_no, patient_id,
                        requested_by_user_id, operation_type, target_id, job_status, current_step,
                        progress, failed_step, error_code, retryable, idempotency_key,
                        created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'RESULT_DOCUMENT', ?, ?, 'LLM_GENERATION', 70, ?, ?, ?, ?,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), requestId, executionNo, patient, requester,
                targetId, jobStatus, failedStep, errorCode, retryable, idempotencyKey);
        em.clear();
    }

    @Test
    void failedStatusExposesStepAndUserMessage() throws Exception {
        writeExecution("req-1", 2, "FAILED", "AI_TIMEOUT", "AI_GENERATION", true, null);

        mvc.perform(get("/api/ai-operations/req-1").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value("req-1"))
                .andExpect(jsonPath("$.operationType").value("RESULT_DOCUMENT"))
                .andExpect(jsonPath("$.jobStatus").value("FAILED"))
                .andExpect(jsonPath("$.resultStatus").doesNotExist())
                .andExpect(jsonPath("$.currentStep").value("LLM_GENERATION"))
                .andExpect(jsonPath("$.progress").value(70))
                .andExpect(jsonPath("$.failedStep").value("AI_GENERATION"))
                .andExpect(jsonPath("$.errorCode").value("AI_TIMEOUT"))
                .andExpect(jsonPath("$.retryable").value(true))
                // execution_no 2는 재시도 1회를 쓴 상태다.
                .andExpect(jsonPath("$.retryCount").value(1))
                .andExpect(jsonPath("$.userMessage").value("AI 처리 중 일시적인 오류가 발생했습니다."))
                .andExpect(jsonPath("$.originalResourceUrl")
                        .value("/api/ai-result-documents/" + targetId));
    }

    @Test
    void statusUsesLatestExecution() throws Exception {
        writeExecution("req-2", 1, "FAILED", "AI_TIMEOUT", "AI_GENERATION", true, null);
        writeExecution("req-2", 2, "SUCCEEDED", null, null, false, "retry-1");

        mvc.perform(get("/api/ai-operations/req-2").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andExpect(jsonPath("$.userMessage").doesNotExist())
                .andExpect(jsonPath("$.retryable").value(false));
    }

    @Test
    void unknownErrorCodeFallsBackToGenericMessage() throws Exception {
        // 모르는 코드를 사용자에게 그대로 보여주지 않는다.
        writeExecution("req-3", 1, "FAILED", "SOMETHING_NEW", "AI_GENERATION", true, null);

        mvc.perform(get("/api/ai-operations/req-3").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userMessage")
                        .value("AI 처리 중 문제가 발생했습니다. 잠시 후 다시 시도해 주세요."));
    }

    @Test
    void nonRetryableCodeIsNotRetryableEvenWhenStoredTrue() throws Exception {
        writeExecution("req-4", 1, "FAILED", "ACCESS_DENIED", "ACCESS_VALIDATION", true, null);

        mvc.perform(get("/api/ai-operations/req-4").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retryable").value(false));
    }

    @Test
    void unknownRequestIsNotFound() throws Exception {
        mvc.perform(get("/api/ai-operations/req-none").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AI_OPERATION_001"));
    }

    @Test
    void unrelatedUserCannotRead() throws Exception {
        writeExecution("req-5", 1, "FAILED", "AI_TIMEOUT", "AI_GENERATION", true, null);

        mvc.perform(get("/api/ai-operations/req-5")
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AI_OPERATION_002"));
    }

    @Test
    void retryOfSucceededRequestIsConflict() throws Exception {
        writeExecution("req-6", 1, "SUCCEEDED", null, null, false, null);

        mvc.perform(post("/api/ai-operations/req-6/retry")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AI_OPERATION_003"));
    }

    @Test
    void retryOfNonRetryableCodeIsConflict() throws Exception {
        writeExecution("req-7", 1, "FAILED", "INVALID_QUESTION_TYPE", "INPUT_VALIDATION", true, null);

        mvc.perform(post("/api/ai-operations/req-7/retry")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AI_OPERATION_004"));
    }

    @Test
    void retryBeyondMaxCountIsBlocked() throws Exception {
        // execution_no 4는 재시도 3회를 쓴 상태다. 기본 상한이 3이므로 막힌다.
        writeExecution("req-8", 4, "FAILED", "AI_TIMEOUT", "AI_GENERATION", true, null);

        mvc.perform(post("/api/ai-operations/req-8/retry")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AI_OPERATION_005"));
    }

    @Test
    void duplicateIdempotencyKeyReturnsExistingExecution() throws Exception {
        writeExecution("req-9", 1, "FAILED", "AI_TIMEOUT", "AI_GENERATION", true, null);
        writeExecution("req-9", 2, "QUEUED", null, null, false, "retry-1");

        // 같은 키로 다시 요청하면 AI를 호출하지 않고 기존 실행을 돌려준다.
        mvc.perform(post("/api/ai-operations/req-9/retry")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"idempotencyKey\":\"retry-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executionNo").value(2))
                .andExpect(jsonPath("$.jobStatus").value("QUEUED"))
                .andExpect(jsonPath("$.statusUrl").value("/api/ai-operations/req-9"));
    }

    @Test
    void unrelatedUserCannotRetry() throws Exception {
        writeExecution("req-10", 1, "FAILED", "AI_TIMEOUT", "AI_GENERATION", true, null);

        mvc.perform(post("/api/ai-operations/req-10/retry")
                        .header("Authorization", "Bearer " + strangerToken)
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AI_OPERATION_002"));
    }

    @Test
    void retryWithoutAiConfigurationIsUnavailable() throws Exception {
        writeExecution("req-11", 1, "FAILED", "AI_TIMEOUT", "AI_GENERATION", true, null);

        // 검증을 모두 통과한 뒤 AI 설정이 없으면 503으로 끊는다.
        mvc.perform(post("/api/ai-operations/req-11/retry")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_OPERATION_006"));
    }

    @Test
    void sameRequestIdSelectsEachRequestersOwnLatestExecution() throws Exception {
        String request = "scope-" + UUID.randomUUID();
        User other = accounts.chooseRole(accounts.loginOrRegister(
                "op-other-" + UUID.randomUUID(), "다른 개인").getKakaoId(), UserRole.PATIENT);
        UUID otherPatient = patients.findByUserId(other.getId()).orElseThrow().getId();
        writeExecution(request, 3, "FAILED", "AI_TIMEOUT", "AI_GENERATION", true, null);
        writeExecutionFor(other.getId(), otherPatient, request, 1,
                "FAILED", "AI_TIMEOUT", "AI_GENERATION", true, null);

        mvc.perform(get("/api/ai-operations/" + request)
                        .header("Authorization", "Bearer " + jwt.create(other)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retryCount").value(0));
        mvc.perform(get("/api/ai-operations/" + request)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retryCount").value(2));
        // B reaches its own retry validation, rather than A's permission check.
        mvc.perform(post("/api/ai-operations/" + request + "/retry")
                        .header("Authorization", "Bearer " + jwt.create(other))
                        .contentType("application/json").content("{}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_OPERATION_006"));
        mvc.perform(get("/api/ai-operations/" + request)
                        .param("requestedByUserId", personal.getId().toString())
                        .header("Authorization", "Bearer " + jwt.create(other)))
                .andExpect(status().isForbidden());
    }

    @Test
    void sameRetryKeyIsScopedToTheSelectedRequester() throws Exception {
        String request = "retry-scope-" + UUID.randomUUID();
        User other = accounts.chooseRole(accounts.loginOrRegister(
                "op-retry-other-" + UUID.randomUUID(), "다른 개인").getKakaoId(), UserRole.PATIENT);
        UUID otherPatient = patients.findByUserId(other.getId()).orElseThrow().getId();
        writeExecution(request, 4, "SUCCEEDED", null, null, false, "shared-key");
        writeExecutionFor(other.getId(), otherPatient, request, 2,
                "QUEUED", null, null, false, "shared-key");

        mvc.perform(post("/api/ai-operations/" + request + "/retry")
                        .header("Authorization", "Bearer " + jwt.create(other))
                        .contentType("application/json").content("{\"idempotencyKey\":\"shared-key\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executionNo").value(2))
                .andExpect(jsonPath("$.jobStatus").value("QUEUED"));
    }

    @Test
    void caregiverSharedAccessRemainsCheckedAndAmbiguityRequiresRequester() throws Exception {
        String request = "shared-" + UUID.randomUUID();
        var relation = cares.request(stranger, accounts.patientInviteCode(personal));
        cares.accept(personal, relation.getId());
        writeExecution(request, 2, "QUEUED", null, null, false, "shared-key");
        mvc.perform(get("/api/ai-operations/" + request)
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isOk());

        User anotherRequester = accounts.chooseRole(accounts.loginOrRegister(
                "op-shared-owner-" + UUID.randomUUID(), "보호자").getKakaoId(), UserRole.CAREGIVER);
        writeExecutionFor(anotherRequester.getId(), patientId, request, 3,
                "SUCCEEDED", null, null, false, null);
        mvc.perform(get("/api/ai-operations/" + request)
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AI_OPERATION_007"));
        mvc.perform(post("/api/ai-operations/" + request + "/retry")
                        .param("requestedByUserId", personal.getId().toString())
                        .header("Authorization", "Bearer " + strangerToken)
                        .contentType("application/json").content("{\"idempotencyKey\":\"shared-key\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executionNo").value(2))
                .andExpect(jsonPath("$.statusUrl").value("/api/ai-operations/" + request
                        + "?requestedByUserId=" + personal.getId()));
        cares.revoke(personal, relation.getId());
        mvc.perform(get("/api/ai-operations/" + request)
                        .param("requestedByUserId", personal.getId().toString())
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isForbidden());
    }
}
