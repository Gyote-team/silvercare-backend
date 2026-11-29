package com.gyote.silvercare.ai_operation.domain;

import java.util.Map;

/**
 * AI 오류 코드를 사용자 문구로 바꿉니다.
 *
 * <p>AI 서버가 내려주는 문구를 쓰지 않고 Spring이 직접 매핑합니다. AI 서버가 멈춘 상태에서도
 * 실패 상태를 보여줄 수 있어야 하기 때문입니다. silvercare-AI-backend의
 * {@code AnalysisErrorCode.user_message()}와 같은 문구를 유지해야 합니다.
 *
 * <p>내부 예외 메시지, 모델 키, 문서 원문은 어떤 문구에도 담지 않습니다.
 */
public final class AiOperationErrorMessage {

    private static final String DEFAULT_MESSAGE = "AI 처리 중 문제가 발생했습니다. 잠시 후 다시 시도해 주세요.";

    private static final Map<String, String> MESSAGES = Map.ofEntries(
            Map.entry("OBJECT_FETCH_FAILED", "문서 파일을 읽지 못했습니다. 잠시 후 다시 시도해 주세요."),
            Map.entry("DOCUMENT_PAGE_SPLIT_FAILED", "문서를 페이지로 나누지 못했습니다. 다른 파일로 다시 올려 주세요."),
            Map.entry("VLM_TIMEOUT", "문서 분석이 제한 시간을 넘었습니다. 잠시 후 다시 시도해 주세요."),
            Map.entry("VLM_RATE_LIMIT", "요청이 많아 잠시 처리하지 못했습니다. 잠시 후 다시 시도해 주세요."),
            Map.entry("STRUCTURE_VALIDATION_FAILED", "문서에서 항목을 정리하지 못했습니다. 원본 문서를 확인해 주세요."),
            Map.entry("AI_TIMEOUT", "AI 처리 중 일시적인 오류가 발생했습니다."),
            Map.entry("AI_GENERATION_FAILED", "AI가 답변을 만들지 못했습니다. 잠시 후 다시 시도해 주세요."),
            Map.entry("SOURCE_NOT_READY", "원본 문서 분석이 끝나지 않았습니다. 분석이 끝난 뒤 다시 시도해 주세요."),
            Map.entry("ACCESS_DENIED", "이 자료를 볼 수 있는 권한이 없습니다."),
            Map.entry("INVALID_QUESTION_TYPE", "의료기록에서 확인할 수 있는 질문으로 바꿔 주세요."),
            Map.entry("UNIT_NOT_COMPARABLE", "검사 단위가 달라 수치를 비교할 수 없습니다."));

    private AiOperationErrorMessage() {
    }

    /**
     * 오류 코드에 대응하는 사용자 문구를 반환합니다.
     *
     * <p>코드가 없으면 null입니다. 모르는 코드는 기본 문구로 바꿉니다. 코드를 그대로
     * 사용자에게 보여주지 않습니다.
     */
    public static String of(String errorCode) {
        if (errorCode == null || errorCode.isBlank()) {
            return null;
        }
        return MESSAGES.getOrDefault(errorCode, DEFAULT_MESSAGE);
    }
}
