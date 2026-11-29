package com.gyote.silvercare.ai_operation.command.application;

import com.gyote.silvercare.ai_operation.domain.entity.AiOperationExecution;
import com.gyote.silvercare.ai_operation.domain.repository.AiOperationExecutionRepository;
import com.gyote.silvercare.ai_operation.error.AiOperationErrorCode;
import com.gyote.silvercare.ai_operation.infrastructure.AiOperationRetryClient;
import com.gyote.silvercare.ai_operation.query.application.AiOperationQueryService;
import com.gyote.silvercare.ai_operation.query.model.AiOperationRetryView;
import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.global.status.ResultStatus;
import com.gyote.silvercare.user.domain.User;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * AI 처리 재시도를 요청합니다.
 *
 * <p>권한과 재시도 가능 여부는 Spring이 검증하고, 실행 순번 발급과 이력 보존은 AI Backend가
 * 담당합니다. 같은 상태 기계를 두 곳에서 관리하지 않기 위해서입니다.
 */
@Service
public class AiOperationCommandService {

    private final AiOperationExecutionRepository executions;
    private final AiOperationQueryService queries;
    private final ObjectProvider<AiOperationRetryClient> retryClients;
    private final int maxRetries;

    public AiOperationCommandService(
            AiOperationExecutionRepository executions,
            AiOperationQueryService queries,
            ObjectProvider<AiOperationRetryClient> retryClients,
            @Value("${silvercare.ai.operation-max-retries:3}") int maxRetries
    ) {
        this.executions = executions;
        this.queries = queries;
        this.retryClients = retryClients;
        this.maxRetries = maxRetries;
    }

    /**
     * 실패한 요청을 다시 시도합니다.
     *
     * <p>같은 idempotencyKey로 들어온 요청은 AI를 호출하지 않고 기존 실행을 돌려줍니다.
     * AI 호출은 트랜잭션 밖에서 합니다.
     */
    @Transactional(propagation = Propagation.NEVER)
    public AiOperationRetryView retry(User actor, String requestId, String idempotencyKey) {
        return retry(actor, requestId, idempotencyKey, null);
    }

    @Transactional(propagation = Propagation.NEVER)
    public AiOperationRetryView retry(
            User actor, String requestId, String idempotencyKey, UUID requestedByUserId
    ) {
        // 원래 요청의 환자와 허용 범위를 현재 사용자 기준으로 다시 검증한다.
        AiOperationExecution latest = queries.require(actor, requestId, requestedByUserId);

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            AiOperationExecution reused = executions
                    .findByRequestedByUserIdAndRequestIdAndIdempotencyKey(
                            latest.getRequestedByUserId(), requestId, idempotencyKey)
                    .orElse(null);
            if (reused != null) {
                return view(reused.getRequestId(), reused.getExecutionNo(),
                        reused.getJobStatus(), reused.getResultStatus(), actor, latest);
            }
        }

        if (latest.getJobStatus() != AiJobStatus.FAILED) {
            throw new BusinessException(AiOperationErrorCode.NOT_FAILED);
        }
        if (!latest.canRetry()) {
            throw new BusinessException(AiOperationErrorCode.NOT_RETRYABLE);
        }
        if (latest.retryCount() >= maxRetries) {
            throw new BusinessException(AiOperationErrorCode.MAX_RETRIES_EXCEEDED);
        }

        AiOperationRetryClient client = retryClients.getIfAvailable();
        if (client == null) {
            throw new BusinessException(AiOperationErrorCode.AI_UNAVAILABLE);
        }
        AiOperationRetryClient.RetryResult result;
        try {
            result = client.requestRetry(requestId, latest.getRequestedByUserId(), idempotencyKey);
        } catch (RuntimeException exception) {
            throw new BusinessException(AiOperationErrorCode.AI_UNAVAILABLE);
        }
        if (result == null || result.executionNo() == null || result.jobStatus() == null) {
            throw new BusinessException(AiOperationErrorCode.AI_UNAVAILABLE);
        }
        return view(
                requestId,
                result.executionNo(),
                AiJobStatus.valueOf(result.jobStatus()),
                result.resultStatus() == null ? null : ResultStatus.valueOf(result.resultStatus()),
                actor, latest
        );
    }

    private static AiOperationRetryView view(
            String requestId, int executionNo, AiJobStatus jobStatus, ResultStatus resultStatus,
            User actor, AiOperationExecution execution
    ) {
        return new AiOperationRetryView(
                requestId,
                executionNo,
                jobStatus,
                resultStatus,
                "/api/ai-operations/" + requestId
                        + (actor.getId().equals(execution.getRequestedByUserId()) ? ""
                        : "?requestedByUserId=" + execution.getRequestedByUserId())
        );
    }
}
