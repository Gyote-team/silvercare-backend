package com.gyote.silvercare.comparison.error;

import com.gyote.silvercare.global.exception.ErrorCode;

import org.springframework.http.HttpStatus;

/** 진료 기록 비교에서 사용하는 도메인 오류입니다. */
public enum ComparisonErrorCode implements ErrorCode {
    NOT_FOUND(HttpStatus.NOT_FOUND, "COMPARISON_001", "비교 작업을 찾을 수 없습니다."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "COMPARISON_002", "이 개인의 진료 기록을 비교할 수 없습니다."),
    VISIT_NOT_FOUND(HttpStatus.NOT_FOUND, "COMPARISON_003", "비교할 방문을 찾을 수 없습니다."),
    SAME_VISIT(HttpStatus.BAD_REQUEST, "COMPARISON_004", "같은 방문끼리는 비교할 수 없습니다."),
    VISIT_NOT_COMPARABLE(
            HttpStatus.BAD_REQUEST, "COMPARISON_005", "두 방문은 같은 개인의 기록이어야 합니다."),
    REQUEST_ID_CONFLICT(
            HttpStatus.CONFLICT, "COMPARISON_007", "이미 다른 비교에 사용된 요청 번호입니다."),
    AI_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE, "COMPARISON_006", "비교 처리를 요청하지 못했습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;

    ComparisonErrorCode(HttpStatus status, String code, String message) {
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
