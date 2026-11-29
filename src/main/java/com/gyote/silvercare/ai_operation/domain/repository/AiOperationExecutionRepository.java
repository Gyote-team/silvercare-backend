package com.gyote.silvercare.ai_operation.domain.repository;

import com.gyote.silvercare.ai_operation.domain.entity.AiOperationExecution;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

/** AI 작업 실행 이력을 조회합니다. 기록은 AI 서버가 합니다. */
public interface AiOperationExecutionRepository
        extends JpaRepository<AiOperationExecution, UUID> {

    /** 그 요청의 가장 최근 실행을 조회합니다. */
    Optional<AiOperationExecution> findFirstByRequestedByUserIdAndRequestIdOrderByExecutionNoDesc(
            UUID requestedByUserId, String requestId);

    List<AiOperationExecution> findByRequestIdOrderByExecutionNoDesc(String requestId);

    /** 같은 요청에서 같은 idempotencyKey로 만든 실행을 조회합니다. */
    Optional<AiOperationExecution> findByRequestedByUserIdAndRequestIdAndIdempotencyKey(
            UUID requestedByUserId, String requestId, String idempotencyKey);
}
