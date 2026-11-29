package com.gyote.silvercare.timeline.error;

import com.gyote.silvercare.global.exception.ErrorCode;

import org.springframework.http.HttpStatus;

/** 진료 타임라인 조회에서 사용하는 도메인 오류입니다. */
public enum TimelineErrorCode implements ErrorCode {
    VISIT_NOT_FOUND(HttpStatus.NOT_FOUND, "TIMELINE_001", "방문을 찾을 수 없습니다."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "TIMELINE_002", "이 개인의 타임라인을 조회할 수 없습니다."),
    ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "TIMELINE_003", "항목을 찾을 수 없습니다."),
    INVALID_CURSOR(HttpStatus.BAD_REQUEST, "TIMELINE_004", "목록 위치 정보가 올바르지 않습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;

    TimelineErrorCode(HttpStatus status, String code, String message) {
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
