package com.gyote.silvercare.comparison.api.dto.response;

import java.time.LocalDate;
import java.util.UUID;

/** 비교할 수 있는 이전 방문 한 건입니다. */
public record ComparableVisitResponseDto(
        UUID visitId,
        LocalDate visitedOn,
        String hospitalName,
        String department,
        int comparableTestCount
) {
}
