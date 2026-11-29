package com.gyote.silvercare.comparison.command.application;

import com.gyote.silvercare.comparison.domain.entity.Comparison;
import com.gyote.silvercare.comparison.domain.repository.ComparisonRepository;
import com.gyote.silvercare.comparison.error.ComparisonErrorCode;
import com.gyote.silvercare.comparison.infrastructure.ComparisonAiClient;
import com.gyote.silvercare.comparison.infrastructure.JdbcComparisonQueryRepository;
import com.gyote.silvercare.comparison.query.model.ComparisonRequestView;
import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.global.exception.GlobalErrorCode;
import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.medical_document.query.application.CareRelationPermissionService;
import com.gyote.silvercare.user.domain.User;
import com.gyote.silvercare.visit.domain.entity.Visit;
import com.gyote.silvercare.visit.domain.repository.VisitRepository;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

/**
 * 비교 요청 등록과 권한·방문 검증을 담당합니다.
 *
 * <p>매칭과 단위 검증은 AI Backend가 수행합니다. 여기서는 요청을 등록하고 문서 범위를
 * 넘기기만 합니다.
 */
@Service
public class ComparisonCommandService {

    private final ComparisonRepository comparisons;
    private final VisitRepository visits;
    private final JdbcComparisonQueryRepository documents;
    private final CareRelationPermissionService permissions;
    private final ObjectProvider<ComparisonAiClient> aiClients;
    private final TransactionTemplate transactions;

    public ComparisonCommandService(
            ComparisonRepository comparisons,
            VisitRepository visits,
            JdbcComparisonQueryRepository documents,
            CareRelationPermissionService permissions,
            ObjectProvider<ComparisonAiClient> aiClients,
            PlatformTransactionManager transactionManager
    ) {
        this.comparisons = comparisons;
        this.visits = visits;
        this.documents = documents;
        this.permissions = permissions;
        this.aiClients = aiClients;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /**
     * 비교 요청을 등록하고 AI에 매칭을 요청합니다.
     *
     * <p>같은 사용자가 같은 requestId로 다시 요청하면 새 비교를 만들지 않고 기존 요청을
     * 반환합니다. AI 호출은 트랜잭션 밖에서 수행합니다.
     */
    @Transactional(propagation = Propagation.NEVER)
    public ComparisonRequestView create(
            User actor,
            UUID requestedPatientId,
            UUID currentVisitId,
            UUID previousVisitId,
            String testItem,
            String requestId
    ) {
        if (requestId == null || requestId.isBlank() || currentVisitId == null || previousVisitId == null) {
            throw new BusinessException(GlobalErrorCode.INVALID_REQUEST);
        }
        if (currentVisitId.equals(previousVisitId)) {
            throw new BusinessException(ComparisonErrorCode.SAME_VISIT);
        }
        UUID patientId = permissions.resolveTargetPatient(actor, requestedPatientId);

        Comparison comparison = transactions.execute(status -> {
            // 같은 requestId로 들어온 중복 요청은 새 비교를 만들지 않는다.
            var existing = comparisons.findByRequestedByUserIdAndRequestId(actor.getId(), requestId);
            if (existing.isPresent()) {
                // 앞의 resolveTargetPatient는 본문에 담겨 온 개인만 확인한다. 기존 비교가
                // 다른 개인의 것이면, 그 개인에 대한 권한이 지금도 있는지는 확인된 바가
                // 없으므로 그대로 돌려주지 않는다. 관계가 끊긴 뒤에도 requestId만 알면
                // 예전 비교를 다시 받아볼 수 있게 되기 때문이다.
                Comparison found = existing.get();
                if (!patientId.equals(found.getPatientId())) {
                    throw new BusinessException(ComparisonErrorCode.REQUEST_ID_CONFLICT);
                }
                return found;
            }
            requireComparableVisit(patientId, currentVisitId);
            requireComparableVisit(patientId, previousVisitId);
            return comparisons.save(Comparison.queued(
                    requestId, patientId, actor.getId(), currentVisitId, previousVisitId, testItem));
        });
        if (comparison == null) {
            throw new BusinessException(ComparisonErrorCode.NOT_FOUND);
        }
        // 이미 처리 중이거나 끝난 요청은 다시 AI에 보내지 않는다.
        if (comparison.getJobStatus() == AiJobStatus.QUEUED) {
            requestMatching(comparison);
        }
        return view(comparison);
    }

    /** 방문이 삭제되지 않았고 같은 개인의 기록인지 확인합니다. */
    private void requireComparableVisit(UUID patientId, UUID visitId) {
        Visit visit = visits.findByIdAndDeletedAtIsNull(visitId)
                .orElseThrow(() -> new BusinessException(ComparisonErrorCode.VISIT_NOT_FOUND));
        if (!visit.getPatientId().equals(patientId)) {
            throw new BusinessException(ComparisonErrorCode.VISIT_NOT_COMPARABLE);
        }
    }

    /** AI에 비교할 문서 범위를 넘깁니다. 실패하면 요청을 실패 상태로 남깁니다. */
    private void requestMatching(Comparison comparison) {
        ComparisonAiClient client = aiClients.getIfAvailable();
        List<UUID> current = documents.findUsableDocumentIds(comparison.getCurrentVisitId());
        List<UUID> previous = documents.findUsableDocumentIds(comparison.getPreviousVisitId());
        if (client == null || current.isEmpty() || previous.isEmpty()) {
            markRequestFailed(comparison.getId());
            throw new BusinessException(ComparisonErrorCode.AI_UNAVAILABLE);
        }
        try {
            client.requestMatching(
                    comparison.getId(),
                    new ComparisonAiClient.MatchRequest(current, previous));
        } catch (RuntimeException exception) {
            markRequestFailed(comparison.getId());
            throw new BusinessException(ComparisonErrorCode.AI_UNAVAILABLE);
        }
    }

    private void markRequestFailed(UUID comparisonId) {
        transactions.executeWithoutResult(status -> comparisons.findById(comparisonId)
                .ifPresent(Comparison::markRequestFailed));
    }

    private static ComparisonRequestView view(Comparison comparison) {
        return new ComparisonRequestView(
                comparison.getRequestId(),
                comparison.getId(),
                comparison.getJobStatus(),
                comparison.getResultStatus(),
                "/api/comparisons/" + comparison.getId() + "/status"
        );
    }
}
