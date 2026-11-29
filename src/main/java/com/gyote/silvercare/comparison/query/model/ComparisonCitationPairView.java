package com.gyote.silvercare.comparison.query.model;

import java.util.UUID;

/** 항목 하나의 이전·현재 근거입니다. 한쪽이 없으면 null입니다. */
public record ComparisonCitationPairView(
        UUID itemId,
        ComparisonCitationView previous,
        ComparisonCitationView current
) {
}
