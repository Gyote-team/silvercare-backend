package com.gyote.silvercare.comparison.domain.entity;

import com.gyote.silvercare.comparison.domain.CitationSide;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** 비교한 값의 원문 근거입니다. 항목마다 이전·현재가 각각 최대 한 건입니다. */
@Entity
@Table(name = "comparison_citations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ComparisonCitation {

    @Id
    private UUID id;

    @Column(name = "comparison_item_id", nullable = false)
    private UUID comparisonItemId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CitationSide side;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "source_item_id")
    private UUID sourceItemId;

    @Column(name = "page_no")
    private Integer pageNo;

    @Column(name = "source_text", nullable = false, columnDefinition = "TEXT")
    private String sourceText;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
