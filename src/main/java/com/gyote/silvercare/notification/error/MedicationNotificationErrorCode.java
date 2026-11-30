package com.gyote.silvercare.notification.error;

import com.gyote.silvercare.global.exception.ErrorCode;

import org.springframework.http.HttpStatus;

public enum MedicationNotificationErrorCode implements ErrorCode {
    INTERNAL_AUTH_REQUIRED(HttpStatus.UNAUTHORIZED, "NOTIFICATION_002", "내부 호출 인증이 필요합니다."),
    INVALID_SUBSCRIPTION(HttpStatus.BAD_REQUEST, "NOTIFICATION_003", "브라우저 알림 구독 정보가 올바르지 않습니다."),
    PUSH_NOT_CONFIGURED(
            HttpStatus.SERVICE_UNAVAILABLE, "NOTIFICATION_004", "브라우저 알림을 아직 사용할 수 없습니다.");
    private final HttpStatus status;
    private final String code, message;

    MedicationNotificationErrorCode(HttpStatus s, String c, String m) {
        status = s;
        code = c;
        message = m;
    }

    /** HTTP 상태를 반환한다. */
    public HttpStatus status() {
        return status;
    }

    /** 고정 오류 코드를 반환한다. */
    public String code() {
        return code;
    }

    /** 사용자 안내 문구를 반환한다. */
    public String message() {
        return message;
    }
}
