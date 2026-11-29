package com.gyote.silvercare.comparison.domain.entity;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * 진료 기록 비교 요청 한 건입니다. Spring이 QUEUED로 만들고, 매칭·단위 검증 결과는
 * AI 서버가 기록합니다.
 */
@Entity
@Table(name = "comparisons")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Comparison {

    @Id
    private UUID id;

    @Column(name = "request_id", nullable = false, length = 100)
    private String requestId;

    @Column(name = "patient_id", nullable = false)
    private UUID patientId;

    @Column(name = "requested_by_user_id", nullable = false)
    private UUID requestedByUserId;

    @Column(name = "current_visit_id", nullable = false)
    private UUID currentVisitId;

    @Column(name = "previous_visit_id", nullable = false)
    private UUID previousVisitId;

    @Column(name = "test_item", length = 200)
    private String testItem;

    // 아래 상태 칼럼은 AI 서버가 기록합니다. Spring은 요청 등록 때만 QUEUED로 넣고 이후 읽기만 합니다.
    @Enumerated(EnumType.STRING)
    @Column(name = "job_status", nullable = false, length = 20)
    private AiJobStatus jobStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "result_status", length = 20, insertable = false, updatable = false)
    private ResultStatus resultStatus;

    @Column(
            name = "excluded_item_count",
            nullable = false,
            insertable = false,
            updatable = false,
            columnDefinition = "integer default 0"
    )
    private int excludedItemCount;

    /** 비교하지 못한 사유 코드를 쉼표로 이은 문자열입니다. AI 서버가 기록합니다. */
    @Column(name = "excluded_reasons", length = 500, insertable = false, updatable = false)
    private String excludedReasons;

    @Column(name = "current_step", length = 50, insertable = false, updatable = false)
    private String currentStep;

    @Column(insertable = false, updatable = false)
    private Integer progress;

    @Column(name = "failed_step", length = 100, insertable = false, updatable = false)
    private String failedStep;

    @Column(name = "error_code", length = 100, insertable = false, updatable = false)
    private String errorCode;

    @Column(
            nullable = false,
            insertable = false,
            updatable = false,
            columnDefinition = "boolean default false"
    )
    private boolean retryable;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at", insertable = false, updatable = false)
    private Instant completedAt;

    @Version
    private long version;

    /** 권한과 방문 검증을 마친 비교 요청을 대기 상태로 만듭니다. */
    public static Comparison queued(
            String requestId,
            UUID patientId,
            UUID requestedByUserId,
            UUID currentVisitId,
            UUID previousVisitId,
            String testItem
    ) {
        Comparison comparison = new Comparison();
        comparison.id = UUID.randomUUID();
        comparison.requestId = requestId;
        comparison.patientId = patientId;
        comparison.requestedByUserId = requestedByUserId;
        comparison.currentVisitId = currentVisitId;
        comparison.previousVisitId = previousVisitId;
        comparison.testItem = testItem;
        comparison.jobStatus = AiJobStatus.QUEUED;
        comparison.createdAt = Instant.now();
        comparison.updatedAt = comparison.createdAt;
        return comparison;
    }

    /**
     * 비교하지 못한 사유 코드를 목록으로 반환합니다. 사유가 없으면 빈 목록입니다.
     *
     * <p>사유는 enum 코드뿐이어서 값에 쉼표가 들어가지 않습니다.
     */
    public List<String> excludedReasonCodes() {
        if (excludedReasons == null || excludedReasons.isBlank()) {
            return List.of();
        }
        return Arrays.stream(excludedReasons.split(","))
                .map(String::trim)
                .filter(code -> !code.isEmpty())
                .toList();
    }

    /** AI 요청 자체가 실패했을 때 사용자에게 보일 상태로 바꿉니다. */
    public void markRequestFailed() {
        jobStatus = AiJobStatus.FAILED;
        updatedAt = Instant.now();
    }
}
