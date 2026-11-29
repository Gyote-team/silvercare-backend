package com.gyote.silvercare.ai_operation.error;

import com.gyote.silvercare.global.exception.ErrorCode;

import org.springframework.http.HttpStatus;

/** AI 작업 상태 조회와 재시도에서 사용하는 도메인 오류입니다. */
public enum AiOperationErrorCode implements ErrorCode {
    NOT_FOUND(HttpStatus.NOT_FOUND, "AI_OPERATION_001", "AI 처리 요청을 찾을 수 없습니다."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "AI_OPERATION_002", "이 AI 처리 요청에 접근할 수 없습니다."),
    NOT_FAILED(HttpStatus.CONFLICT, "AI_OPERATION_003", "실패한 요청만 다시 시도할 수 있습니다."),
    NOT_RETRYABLE(HttpStatus.CONFLICT, "AI_OPERATION_004", "다시 시도해도 결과가 달라지지 않는 요청입니다."),
    MAX_RETRIES_EXCEEDED(HttpStatus.CONFLICT, "AI_OPERATION_005", "재시도 횟수를 모두 사용했습니다."),
    AI_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE, "AI_OPERATION_006", "재시도를 요청하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    AMBIGUOUS_REQUEST(HttpStatus.CONFLICT, "AI_OPERATION_007", "조회할 AI 처리 요청의 요청자를 지정해 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;

    AiOperationErrorCode(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    /** 오류에 대응하는 HTTP 상태를 반환합니다. */
    @Override
    public HttpStatus status() {
        return status;
    }

    /** 클라이언트가 구분할 도메인 오류 코드를 반환합니다. */
    @Override
    public String code() {
        return code;
    }

    /** 사용자에게 표시할 오류 설명을 반환합니다. 내부 정보는 포함하지 않습니다. */
    @Override
    public String message() {
        return message;
    }
}
