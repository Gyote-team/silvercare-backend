package com.gyote.silvercare.home.error;

import com.gyote.silvercare.global.exception.ErrorCode;

import org.springframework.http.HttpStatus;

public enum HomeErrorCode implements ErrorCode {
    ACCESS_DENIED;

    /** 홈 역할 또는 계정 상태가 올바르지 않으면 접근을 거절한다. */
    public HttpStatus status() {
        return HttpStatus.FORBIDDEN;
    }

    /** 홈 권한 오류의 고정 코드를 반환한다. */
    public String code() {
        return "HOME_001";
    }

    /** 내부 정보 없이 접근 제한을 안내한다. */
    public String message() {
        return "현재 역할로 이 홈을 조회할 수 없습니다.";
    }
}
