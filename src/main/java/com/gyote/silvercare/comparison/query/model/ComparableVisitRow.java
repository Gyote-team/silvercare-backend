package com.gyote.silvercare.comparison.query.model;

import java.time.LocalDate;
import java.util.UUID;

/** 비교할 수 있는 이전 방문 한 건입니다. */
public record ComparableVisitRow(
        UUID visitId,
        LocalDate visitedOn,
        String hospitalName,
        String department,
        int comparableTestCount
) {
}
