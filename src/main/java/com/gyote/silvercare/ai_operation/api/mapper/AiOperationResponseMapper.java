package com.gyote.silvercare.ai_operation.api.mapper;

import com.gyote.silvercare.ai_operation.api.dto.response.AiOperationRetryResponseDto;
import com.gyote.silvercare.ai_operation.api.dto.response.AiOperationStatusResponseDto;
import com.gyote.silvercare.ai_operation.query.model.AiOperationRetryView;
import com.gyote.silvercare.ai_operation.query.model.AiOperationStatusView;

import org.springframework.stereotype.Component;

/** 조회 모델을 API 응답으로 변환합니다. */
@Component
public class AiOperationResponseMapper {

    /** AI 처리 상태를 응답으로 변환합니다. */
    public AiOperationStatusResponseDto toResponse(AiOperationStatusView view) {
        return new AiOperationStatusResponseDto(
                view.requestId(),
                view.operationType(),
                view.jobStatus(),
                view.resultStatus(),
                view.currentStep(),
                view.progress(),
                view.failedStep(),
                view.errorCode(),
                view.retryable(),
                view.retryCount(),
                view.userMessage(),
                view.originalResourceUrl()
        );
    }

    /** 재시도 결과를 응답으로 변환합니다. */
    public AiOperationRetryResponseDto toResponse(AiOperationRetryView view) {
        return new AiOperationRetryResponseDto(
                view.requestId(),
                view.executionNo(),
                view.jobStatus(),
                view.resultStatus(),
                view.statusUrl()
        );
    }
}
