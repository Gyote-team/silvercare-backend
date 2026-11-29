package com.gyote.silvercare.ai_operation.domain.entity;

import com.gyote.silvercare.ai_operation.domain.OperationType;
import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * AI 작업 실행 한 건입니다. 모든 값은 AI 서버가 기록하고 Spring은 읽기만 합니다.
 *
 * <p>재시도는 같은 requestId에 executionNo를 올린 새 행으로 남고, 이전 실행 행은 갱신하지
 * 않습니다. 그래서 실패 이력이 그대로 보존됩니다.
 */
@Entity
@Table(name = "ai_operation_executions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiOperationExecution {

    /** 다시 시도해도 결과가 달라지지 않는 오류입니다. silvercare-AI-backend와 같은 목록입니다. */
    private static final Set<String> NON_RETRYABLE_CODES =
            Set.of("ACCESS_DENIED", "INVALID_QUESTION_TYPE", "UNIT_NOT_COMPARABLE");

    @Id
    private UUID id;

    @Column(name = "request_id", nullable = false, length = 100)
    private String requestId;

    @Column(name = "execution_no", nullable = false)
    private int executionNo;

    @Column(name = "patient_id", nullable = false)
    private UUID patientId;

    @Column(name = "requested_by_user_id", nullable = false)
    private UUID requestedByUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation_type", nullable = false, length = 30)
    private OperationType operationType;

    @Column(name = "target_id")
    private UUID targetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "job_status", nullable = false, length = 20)
    private AiJobStatus jobStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "result_status", length = 20)
    private ResultStatus resultStatus;

    @Column(name = "current_step", length = 50)
    private String currentStep;

    private Integer progress;

    @Column(name = "failed_step", length = 100)
    private String failedStep;

    @Column(name = "error_code", length = 100)
    private String errorCode;

    @Column(nullable = false)
    private boolean retryable;

    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    /**
     * 사용자에게 보여줄 재시도 가능 여부를 반환합니다.
     *
     * <p>저장된 retryable에 재시도 불가 코드 규칙을 한 번 더 적용합니다. 코드 목록이 바뀌었을 때
     * 과거 행이 잘못된 판단을 하지 않게 하기 위해서입니다.
     */
    public boolean canRetry() {
        if (jobStatus != AiJobStatus.FAILED) {
            return false;
        }
        return retryable && !NON_RETRYABLE_CODES.contains(errorCode);
    }

    /** 사용자가 지금까지 재시도한 횟수입니다. 첫 실행은 0입니다. */
    public int retryCount() {
        return executionNo - 1;
    }
}
