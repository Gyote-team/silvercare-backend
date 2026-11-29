package com.gyote.silvercare.comparison.api.dto.response;

import java.util.UUID;

/** 항목 하나의 이전·현재 근거입니다. 한쪽이 없으면 null입니다. */
public record ComparisonCitationPairResponseDto(
        UUID itemId,
        ComparisonCitationResponseDto previous,
        ComparisonCitationResponseDto current
) {
}
