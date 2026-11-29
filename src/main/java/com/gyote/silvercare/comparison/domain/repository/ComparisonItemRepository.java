package com.gyote.silvercare.comparison.domain.repository;

import com.gyote.silvercare.comparison.domain.entity.ComparisonItem;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** 비교한 검사 항목을 조회합니다. 값은 AI 서버가 기록합니다. */
public interface ComparisonItemRepository extends JpaRepository<ComparisonItem, UUID> {

    /** 비교 한 건의 항목을 검사 이름 순으로 조회합니다. */
    List<ComparisonItem> findByComparisonIdOrderByTestNameAscIdAsc(UUID comparisonId);
}
