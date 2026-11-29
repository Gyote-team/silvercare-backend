package com.gyote.silvercare.ai_operation.domain;

/** 상태를 추적하는 AI 작업의 종류입니다. FC-15 operationType. */
public enum OperationType {
    /** 문서 쉬운 설명 생성입니다. */
    DOCUMENT_EXPLANATION,
    /** 결과 문서(채팅 답변) 생성입니다. */
    RESULT_DOCUMENT,
    /** 진료 기록 비교입니다. */
    COMPARISON
}
