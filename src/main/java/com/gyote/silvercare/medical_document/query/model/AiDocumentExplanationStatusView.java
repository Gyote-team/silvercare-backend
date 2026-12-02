package com.gyote.silvercare.medical_document.query.model;

import com.gyote.silvercare.medical_document.query.model.DocumentExplanationStatus;
import com.gyote.silvercare.global.status.ResultStatus;

import java.time.Instant;
import java.util.UUID;

public record AiDocumentExplanationStatusView(
        UUID documentId,
        DocumentExplanationStatus jobStatus,
        ResultStatus resultStatus,
        String currentStep,
        Integer progress,
        Instant completedAt,
        String detailUrl,
        String failedStep,
        String errorCode,
        boolean retryable,
        String originalDocumentUrl
) {
}
