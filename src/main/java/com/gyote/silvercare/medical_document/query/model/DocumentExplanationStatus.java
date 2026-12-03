package com.gyote.silvercare.medical_document.query.model;

/** 문서 설명 조회 상태. 실제 AI 작업이 없는 경우도 표현하며 DB 작업 상태와 구분합니다. */
public enum DocumentExplanationStatus {
    NOT_REQUESTED,
    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED,
    CANCELED
}
