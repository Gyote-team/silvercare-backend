package com.gyote.silvercare.timeline.api.dto.response;

import java.util.List;
import java.util.UUID;

/** 방문의 문서 처리 상태 목록입니다. */
public record TimelineDocumentStatusPageResponseDto(
        UUID visitId,
        List<TimelineDocumentStatusResponseDto> documents
) {
}
