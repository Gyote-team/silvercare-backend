package com.gyote.silvercare.comparison.domain.repository;

import com.gyote.silvercare.comparison.domain.entity.ComparisonCitation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** 비교 결과의 원문 근거를 조회합니다. */
public interface ComparisonCitationRepository extends JpaRepository<ComparisonCitation, UUID> {

    /** 주어진 항목들의 근거를 한 번에 조회합니다. */
    List<ComparisonCitation> findByComparisonItemIdInOrderByComparisonItemIdAscSideAsc(
            List<UUID> comparisonItemIds);
}
