package com.gyote.silvercare.ai_operation.api.controller;

import com.gyote.silvercare.ai_operation.api.dto.request.RetryAiOperationRequestDto;
import com.gyote.silvercare.ai_operation.api.dto.response.AiOperationRetryResponseDto;
import com.gyote.silvercare.ai_operation.api.mapper.AiOperationResponseMapper;
import com.gyote.silvercare.ai_operation.command.application.AiOperationCommandService;
import com.gyote.silvercare.ai_operation.error.AiOperationErrorCode;
import com.gyote.silvercare.ai_operation.query.application.AiOperationQueryService;
import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.previsit_summary.api.mapper.PrevisitSummaryResponseMapper;
import com.gyote.silvercare.previsit_summary.error.PrevisitSummaryErrorCode;
import com.gyote.silvercare.previsit_summary.query.application.PrevisitSummaryQueryService;
import com.gyote.silvercare.user.domain.User;
import com.gyote.silvercare.user.error.UserErrorCode;
import com.gyote.silvercare.user.query.application.UserQueryService;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** AI 처리 상태 조회와 재시도 API를 제공합니다. */
@RestController
@RequestMapping("/api/ai-operations")
@RequiredArgsConstructor
public class AiOperationApiController {

    private final AiOperationQueryService queries;
    private final AiOperationCommandService commands;
    private final AiOperationResponseMapper mapper;
    private final PrevisitSummaryQueryService previsitQueries;
    private final PrevisitSummaryResponseMapper previsitMapper;
    private final UserQueryService users;

    /** AI 처리 상태와 실패 단계를 조회합니다. */
    @GetMapping("/{requestId}")
    public Object status(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable String requestId,
            @RequestParam(required = false) UUID requestedByUserId
    ) {
        User actor = actor(principal);
        try {
            return mapper.toResponse(queries.status(actor, requestId, requestedByUserId));
        } catch (BusinessException exception) {
            if (requestedByUserId != null || exception.getErrorCode() != AiOperationErrorCode.NOT_FOUND) {
                throw exception;
            }
            return previsitStatus(actor, requestId, exception);
        }
    }

    /** 실패한 AI 처리를 다시 시도합니다. 같은 idempotencyKey면 기존 실행을 반환합니다. */
    @PostMapping("/{requestId}/retry")
    public AiOperationRetryResponseDto retry(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable String requestId,
            @RequestParam(required = false) UUID requestedByUserId,
            @Valid @RequestBody(required = false) RetryAiOperationRequestDto body
    ) {
        String idempotencyKey = body == null ? null : body.idempotencyKey();
        return mapper.toResponse(commands.retry(
                actor(principal), requestId, idempotencyKey, requestedByUserId));
    }

    /** 인증 정보에서 현재 요청 사용자를 조회합니다. */
    private User actor(OAuth2User principal) {
        Object userId = principal.getAttributes().get("userId");
        if (userId == null) {
            throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
        }
        return users.requireById(UUID.fromString(String.valueOf(userId)));
    }

    /** 기존 진료 전 요약 작업도 같은 공통 상태 URL에서 조회되도록 연결합니다. */
    private Object previsitStatus(User actor, String requestId, BusinessException notFound) {
        final UUID previsitRequestId;
        try {
            previsitRequestId = UUID.fromString(requestId);
        } catch (IllegalArgumentException exception) {
            throw notFound;
        }
        try {
            return previsitMapper.operation(previsitQueries.operation(actor, previsitRequestId));
        } catch (BusinessException exception) {
            if (exception.getErrorCode() == PrevisitSummaryErrorCode.NOT_FOUND) {
                throw notFound;
            }
            throw exception;
        }
    }
}
