package com.gyote.silvercare.comparison.query.model;

import java.util.UUID;

/** 비교한 값 한쪽의 원문 근거입니다. */
public record ComparisonCitationView(
        UUID citationId,
        UUID documentId,
        Integer pageNo,
        String sourceText
) {
}
