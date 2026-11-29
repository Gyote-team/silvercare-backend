package com.gyote.silvercare.timeline.domain;

/** 타임라인에서 상세 화면으로 이동할 수 있는 항목 종류입니다. */
public enum TimelineItemType {
    /** 건강기록입니다. */
    HEALTH_RECORD,
    /** 의료문서입니다. */
    DOCUMENT,
    /** 문서 쉬운 설명입니다. */
    EXPLANATION,
    /** 할 일 후보입니다. */
    ACTION_ITEM,
    /** 일정입니다. */
    SCHEDULE
}
