package com.gyote.silvercare.comparison.query.model;

import com.gyote.silvercare.comparison.domain.ChangeType;
import com.gyote.silvercare.comparison.domain.MatchStatus;
import com.gyote.silvercare.comparison.domain.UnitStatus;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * 비교한 검사 항목 하나입니다.
 *
 * <p>단위가 검증되지 않은 항목은 previousValue·currentValue·difference·changeType이
 * 모두 null입니다. 의학적 정상·비정상 판단은 담지 않습니다.
 */
public record ComparisonItemView(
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
