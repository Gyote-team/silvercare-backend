package com.gyote.silvercare.comparison.domain;

/** 검사 단위 검증 결과입니다. 값은 AI 서버가 기록합니다. */
public enum UnitStatus {
    /** 양쪽 단위가 같아 그대로 비교한 상태입니다. */
    VALID,
    /** 승인된 변환 규칙으로 단위를 맞춘 상태입니다. */
    CONVERTED,
    /** 단위를 맞출 수 없어 변화량을 계산하지 않은 상태입니다. */
    NOT_COMPARABLE
}
