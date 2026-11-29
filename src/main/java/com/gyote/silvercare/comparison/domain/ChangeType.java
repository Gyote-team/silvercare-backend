package com.gyote.silvercare.comparison.domain;

/** 수치 변화 방향입니다. 의학적 정상·비정상 판단은 포함하지 않습니다. */
public enum ChangeType {
    /** 현재 값이 이전 값보다 큰 상태입니다. */
    INCREASED,
    /** 현재 값이 이전 값보다 작은 상태입니다. */
    DECREASED,
    /** 두 값이 같은 상태입니다. */
    UNCHANGED
}
