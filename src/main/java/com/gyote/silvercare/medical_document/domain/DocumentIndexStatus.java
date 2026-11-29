package com.gyote.silvercare.medical_document.domain;

/** 문서 검색 인덱스(조각·임베딩) 처리 상태입니다. 값은 AI 서버가 기록합니다. */
public enum DocumentIndexStatus {
    /** 인덱싱을 기다리는 상태입니다. */
    PENDING,
    /** 인덱싱이 진행 중인 상태입니다. */
    INDEXING,
    /** 인덱싱이 끝나 검색에 쓸 수 있는 상태입니다. */
    READY,
    /** 원문이 없거나 청크가 0개라 색인을 건너뛴 상태입니다. */
    SKIPPED,
    /** 인덱싱 중 오류가 발생한 상태입니다. */
    FAILED
}
