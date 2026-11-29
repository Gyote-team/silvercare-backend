package com.gyote.silvercare.comparison.domain.repository;

import com.gyote.silvercare.comparison.domain.entity.Comparison;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** 비교 요청을 저장하고 멱등 처리를 위해 기존 요청을 찾습니다. */
public interface ComparisonRepository extends JpaRepository<Comparison, UUID> {

    /** 같은 사용자가 같은 requestId로 다시 요청했는지 확인합니다. */
    Optional<Comparison> findByRequestedByUserIdAndRequestId(UUID requestedByUserId, String requestId);
}
