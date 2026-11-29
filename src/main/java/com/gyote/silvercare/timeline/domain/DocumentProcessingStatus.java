package com.gyote.silvercare.timeline.domain;

/**
 * 화면에 보여줄 문서 처리 상태입니다.
 *
 * <p>UNKNOWN은 화면 응답에만 쓰고 저장 상태로 쓰지 않습니다. 저장된 값이 이 목록에 없을 때만
 * 나타납니다.
 */
public enum DocumentProcessingStatus {
    /** 업로드만 끝난 상태입니다. */
    UPLOADED,
    /** 분석이 진행 중인 상태입니다. */
    PROCESSING,
    /** 분석이 끝나 사용할 수 있는 상태입니다. */
    READY,
    /** 분석은 끝났지만 사람이 확인해야 하는 상태입니다. */
    NEEDS_REVIEW,
    /** 분석이 실패한 상태입니다. */
    FAILED,
    /** 삭제된 상태입니다. */
    DELETED,
    /** 알 수 없는 상태입니다. */
    UNKNOWN;

    /** 저장된 문자열을 화면 상태로 바꿉니다. 목록에 없으면 UNKNOWN입니다. */
    public static DocumentProcessingStatus from(String stored) {
        if (stored == null || stored.isBlank()) {
            return UNKNOWN;
        }
        for (DocumentProcessingStatus status : values()) {
            if (status != UNKNOWN && status.name().equals(stored)) {
                return status;
            }
        }
        return UNKNOWN;
    }
}
