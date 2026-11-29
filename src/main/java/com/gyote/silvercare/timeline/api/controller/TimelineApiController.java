package com.gyote.silvercare.timeline.api.controller;

import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.timeline.api.dto.response.TimelineDocumentStatusPageResponseDto;
import com.gyote.silvercare.timeline.api.dto.response.TimelinePageResponseDto;
import com.gyote.silvercare.timeline.api.dto.response.TimelineRouteResponseDto;
import com.gyote.silvercare.timeline.api.dto.response.TimelineVisitDetailResponseDto;
import com.gyote.silvercare.timeline.api.mapper.TimelineResponseMapper;
import com.gyote.silvercare.timeline.domain.TimelineItemType;
import com.gyote.silvercare.timeline.query.application.TimelineQueryService;
import com.gyote.silvercare.user.domain.User;
import com.gyote.silvercare.user.error.UserErrorCode;
import com.gyote.silvercare.user.query.application.UserQueryService;

import lombok.RequiredArgsConstructor;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

/** 진료 타임라인 조회 API를 제공합니다. */
@RestController
@RequestMapping("/api/timeline")
@RequiredArgsConstructor
public class TimelineApiController {

    private final TimelineQueryService queries;
    private final TimelineResponseMapper mapper;
    private final UserQueryService users;

    /** 방문일 최신순으로 타임라인을 조회합니다. */
    @GetMapping
    public TimelinePageResponseDto timeline(
            @AuthenticationPrincipal OAuth2User principal,
            @RequestParam(required = false) UUID patientId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size
    ) {
        return mapper.toResponse(
                queries.visits(actor(principal), patientId, from, to, cursor, size));
    }

    /** 방문 상세와 하위 항목 식별자를 조회합니다. */
    @GetMapping("/visits/{visitId}")
    public TimelineVisitDetailResponseDto visitDetail(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable UUID visitId
    ) {
        return mapper.toResponse(queries.visitDetail(actor(principal), visitId));
    }

    /** 방문의 문서 처리 상태를 조회합니다. */
    @GetMapping("/visits/{visitId}/documents/status")
    public TimelineDocumentStatusPageResponseDto documentStatuses(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable UUID visitId
    ) {
        return mapper.toResponse(
                visitId, queries.documentStatuses(actor(principal), visitId));
    }

    /** 항목에서 상세 화면으로 가는 경로를 조회합니다. */
    @GetMapping("/items/{itemType}/{itemId}/route")
    public TimelineRouteResponseDto route(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable TimelineItemType itemType,
            @PathVariable UUID itemId,
            @RequestParam(required = false) String cursor
    ) {
        return mapper.toResponse(queries.route(actor(principal), itemType, itemId, cursor));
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
