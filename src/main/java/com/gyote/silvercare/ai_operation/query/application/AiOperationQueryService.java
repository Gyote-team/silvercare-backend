package com.gyote.silvercare.ai_operation.query.application;

import com.gyote.silvercare.ai_operation.domain.AiOperationErrorMessage;
import com.gyote.silvercare.ai_operation.domain.OperationType;
import com.gyote.silvercare.ai_operation.domain.entity.AiOperationExecution;
import com.gyote.silvercare.ai_operation.domain.repository.AiOperationExecutionRepository;
import com.gyote.silvercare.ai_operation.error.AiOperationErrorCode;
import com.gyote.silvercare.ai_operation.query.model.AiOperationStatusView;
import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.medical_document.query.application.CareRelationPermissionService;
import com.gyote.silvercare.user.domain.User;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.LinkedHashMap;
import java.util.UUID;

/**
 * AI 처리 상태를 조회합니다.
 *
 * <p>AI 서버를 호출하지 않고 저장된 실행 이력만 읽습니다. AI 서버가 멈춘 상태에서도 실패
 * 상태를 보여줄 수 있어야 하기 때문입니다.
 */
@Service
@Transactional(readOnly = true)
public class AiOperationQueryService {

    /** AI가 실패해도 원본은 볼 수 있도록 안내하는 주소입니다. */
    private static final Map<OperationType, String> ORIGINAL_RESOURCE_PATHS = Map.of(
            OperationType.DOCUMENT_EXPLANATION, "/api/ai-documents/",
            OperationType.RESULT_DOCUMENT, "/api/ai-result-documents/",
            OperationType.COMPARISON, "/api/comparisons/");

    private final AiOperationExecutionRepository executions;
    private final CareRelationPermissionService permissions;

    public AiOperationQueryService(
            AiOperationExecutionRepository executions,
            CareRelationPermissionService permissions
    ) {
        this.executions = executions;
        this.permissions = permissions;
    }

    /** 그 요청의 최신 실행 상태와 실패 단계를 반환합니다. */
    public AiOperationStatusView status(User actor, String requestId) {
        return status(actor, requestId, null);
    }

    public AiOperationStatusView status(User actor, String requestId, UUID requestedByUserId) {
        AiOperationExecution execution = require(actor, requestId, requestedByUserId);
        return new AiOperationStatusView(
                execution.getRequestId(),
                execution.getOperationType(),
                execution.getJobStatus(),
                execution.getResultStatus(),
                execution.getCurrentStep(),
                execution.getProgress(),
                execution.getFailedStep(),
                execution.getErrorCode(),
                execution.canRetry(),
                execution.retryCount(),
                AiOperationErrorMessage.of(execution.getErrorCode()),
                originalResourceUrl(execution)
        );
    }

    /** 최신 실행을 찾고 현재 사용자의 접근 권한을 확인합니다. */
    public AiOperationExecution require(User actor, String requestId) {
        return require(actor, requestId, null);
    }

    public AiOperationExecution require(User actor, String requestId, UUID requestedByUserId) {
        AiOperationExecution execution = executions
                .findFirstByRequestedByUserIdAndRequestIdOrderByExecutionNoDesc(
                        requestedByUserId == null ? actor.getId() : requestedByUserId, requestId)
                .orElse(null);
        if (execution == null && requestedByUserId == null) {
            // Preserve patient/caregiver access to an unambiguous shared request.
            // Never choose another requester's execution just because its number is higher.
            var candidates = executions.findByRequestIdOrderByExecutionNoDesc(requestId);
            Map<UUID, AiOperationExecution> accessible = new LinkedHashMap<>();
            for (AiOperationExecution candidate : candidates) {
                if (permissions.hasDocumentAccess(actor, candidate.getPatientId())) {
                    accessible.putIfAbsent(candidate.getRequestedByUserId(), candidate);
                }
            }
            if (accessible.size() > 1) {
                throw new BusinessException(AiOperationErrorCode.AMBIGUOUS_REQUEST);
            }
            if (accessible.isEmpty()) {
                throw new BusinessException(candidates.isEmpty()
                        ? AiOperationErrorCode.NOT_FOUND : AiOperationErrorCode.ACCESS_DENIED);
            }
            execution = accessible.values().iterator().next();
        }
        if (execution == null) {
            throw new BusinessException(AiOperationErrorCode.NOT_FOUND);
        }
        if (!permissions.hasDocumentAccess(actor, execution.getPatientId())) {
            throw new BusinessException(AiOperationErrorCode.ACCESS_DENIED);
        }
        return execution;
    }

    private static String originalResourceUrl(AiOperationExecution execution) {
        if (execution.getTargetId() == null) {
            return null;
        }
        String prefix = ORIGINAL_RESOURCE_PATHS.get(execution.getOperationType());
        return prefix == null ? null : prefix + execution.getTargetId();
    }
}
