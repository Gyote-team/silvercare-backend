package com.gyote.silvercare.comparison.domain.entity;

import com.gyote.silvercare.comparison.domain.ChangeType;
import com.gyote.silvercare.comparison.domain.MatchStatus;
import com.gyote.silvercare.comparison.domain.UnitStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * 비교한 검사 항목 한 건입니다. 모든 값은 AI 서버가 기록하고 Spring은 읽기만 합니다.
 *
 * <p>원본 값(original)과 비교용 값(comparison)을 모두 보존합니다. 단위를 맞출 수 없는
 * 항목은 difference와 changeType을 가지지 않습니다.
 */
@Entity
@Table(name = "comparison_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ComparisonItem {

    @Id
    private UUID id;

    @Column(name = "comparison_id", nullable = false)
    private UUID comparisonId;

    @Column(name = "test_name", nullable = false, length = 200)
    private String testName;

    @Column(name = "previous_source_item_id")
    private UUID previousSourceItemId;

    @Column(name = "current_source_item_id")
    private UUID currentSourceItemId;

    @Column(name = "previous_raw_name", length = 200)
    private String previousRawName;

    @Column(name = "current_raw_name", length = 200)
    private String currentRawName;

    @Column(name = "original_previous_value", length = 500)
    private String originalPreviousValue;

    @Column(name = "original_previous_unit", length = 50)
    private String originalPreviousUnit;

    @Column(name = "original_current_value", length = 500)
    private String originalCurrentValue;

    @Column(name = "original_current_unit", length = 50)
    private String originalCurrentUnit;

    @Column(name = "comparison_value_previous", precision = 20, scale = 6)
    private BigDecimal comparisonValuePrevious;

    @Column(name = "comparison_value_current", precision = 20, scale = 6)
    private BigDecimal comparisonValueCurrent;

    @Column(name = "comparison_unit", length = 50)
    private String comparisonUnit;

    @Column(precision = 20, scale = 6)
    private BigDecimal difference;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_type", length = 20)
    private ChangeType changeType;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_status", nullable = false, length = 20)
    private MatchStatus matchStatus;

    @Column(name = "match_confidence", precision = 5, scale = 4)
    private BigDecimal matchConfidence;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit_status", nullable = false, length = 20)
    private UnitStatus unitStatus;

    @Column(name = "conversion_rule_version", length = 50)
    private String conversionRuleVersion;

    @Column(name = "not_comparable_reason", length = 100)
    private String notComparableReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /**
     * 단위가 검증된 항목인지 반환합니다. 검증되지 않은 항목의 변화량은 사용자에게 내려보내지 않습니다.
     */
    public boolean hasComparableUnit() {
        return unitStatus != UnitStatus.NOT_COMPARABLE;
    }
}
