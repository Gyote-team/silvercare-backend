package com.gyote.silvercare.comparison.api.controller;

import com.gyote.silvercare.comparison.api.dto.request.CreateComparisonRequestDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparableVisitPageResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonCitationsResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonDetailResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonRequestResponseDto;
import com.gyote.silvercare.comparison.api.dto.response.ComparisonStatusResponseDto;
import com.gyote.silvercare.comparison.api.mapper.ComparisonResponseMapper;
import com.gyote.silvercare.comparison.command.application.ComparisonCommandService;
import com.gyote.silvercare.comparison.query.application.ComparisonQueryService;
import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.user.domain.User;
import com.gyote.silvercare.user.error.UserErrorCode;
import com.gyote.silvercare.user.query.application.UserQueryService;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** 진료 기록 비교 요청과 결과 조회 API를 제공합니다. */
@RestController
@RequestMapping("/api/comparisons")
@RequiredArgsConstructor
public class ComparisonApiController {

    private final ComparisonCommandService commands;
    private final ComparisonQueryService queries;
    private final ComparisonResponseMapper mapper;
    private final UserQueryService users;

    /** 비교 요청을 등록합니다. 같은 requestId로 다시 보내면 기존 요청을 반환합니다. */
    @PostMapping
    public ComparisonRequestResponseDto create(
            @AuthenticationPrincipal OAuth2User principal,
            @Valid @RequestBody CreateComparisonRequestDto body
    ) {
        return mapper.toResponse(commands.create(
                actor(principal),
                body.patientId(),
                body.currentVisitId(),
                body.previousVisitId(),
                body.testItem(),
                body.requestId()
        ));
    }

    /** 비교할 수 있는 이전 방문 목록을 조회합니다. 비교할 항목이 없으면 빈 목록입니다. */
    @GetMapping("/visits")
    public ComparableVisitPageResponseDto comparableVisits(
            @AuthenticationPrincipal OAuth2User principal,
            @RequestParam(required = false) UUID patientId,
            @RequestParam UUID currentVisitId
    ) {
        return mapper.toResponse(
                queries.comparableVisits(actor(principal), patientId, currentVisitId));
    }

    /** 비교 처리 상태와 제외 사유를 조회합니다. */
    @GetMapping("/{comparisonId}/status")
    public ComparisonStatusResponseDto status(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable UUID comparisonId
    ) {
        return mapper.toResponse(queries.status(actor(principal), comparisonId));
    }

    /** 비교 결과 상세를 조회합니다. */
    @GetMapping("/{comparisonId}")
    public ComparisonDetailResponseDto detail(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable UUID comparisonId
    ) {
        return mapper.toResponse(queries.detail(actor(principal), comparisonId));
    }

    /** 비교 결과의 이전·현재 원문 근거를 조회합니다. */
    @GetMapping("/{comparisonId}/citations")
    public ComparisonCitationsResponseDto citations(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable UUID comparisonId
    ) {
        return mapper.toCitationsResponse(
                comparisonId, queries.citations(actor(principal), comparisonId));
    }

    /** 인증 정보에서 현재 요청 사용자를 조회합니다. */
    private User actor(OAuth2User principal) {
        Object userId = principal.getAttributes().get("userId");
        if (userId == null) {
            throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
        }
        return users.requireById(UUID.fromString(String.valueOf(userId)));
    }
}
