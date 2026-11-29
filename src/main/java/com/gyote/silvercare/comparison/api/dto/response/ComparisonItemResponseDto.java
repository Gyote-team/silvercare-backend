package com.gyote.silvercare.comparison.api.dto.response;

import com.gyote.silvercare.comparison.domain.ChangeType;
import com.gyote.silvercare.comparison.domain.MatchStatus;
import com.gyote.silvercare.comparison.domain.UnitStatus;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * 비교한 검사 항목 하나입니다.
 *
 * <p>단위가 검증되지 않은 항목은 수치와 변화량이 null입니다. 의학적 정상·비정상 판단은
 * 담지 않습니다.
 */
public record ComparisonItemResponseDto(
        UUID itemId,
        String testName,
        BigDecimal previousValue,
        BigDecimal currentValue,
        String unit,
        BigDecimal difference,
        ChangeType changeType,
        MatchStatus matchStatus,
        BigDecimal matchConfidence,
        UnitStatus unitStatus,
        String notComparableReason,
        UUID previousCitationId,
        UUID currentCitationId
) {
}
