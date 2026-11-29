package com.gyote.silvercare.timeline.api.dto.response;

import com.gyote.silvercare.global.status.AiJobStatus;
import com.gyote.silvercare.timeline.domain.DocumentProcessingStatus;

import java.time.Instant;
import java.util.UUID;

/** 문서 한 건의 처리 상태입니다. */
public record TimelineDocumentStatusResponseDto(
        UUID documentId,
        String documentName,
        String documentType,
        DocumentProcessingStatus documentStatus,
        AiJobStatus jobStatus,
        String currentStep,
        Integer progress,
        Instant updatedAt,
        boolean retryable
) {
}
