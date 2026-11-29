package com.gyote.silvercare.comparison.domain;

/** 두 방문의 검사 항목이 같은 검사로 확인되었는지 나타냅니다. */
public enum MatchStatus {
    /** 같은 검사로 확인된 상태입니다. */
    MATCHED,
    /** 같은 검사라고 단정할 수 없는 상태입니다. */
    UNMATCHED
}
