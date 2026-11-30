package com.gyote.silvercare.notification.api.controller;

import com.gyote.silvercare.notification.api.dto.request.*;
import com.gyote.silvercare.notification.api.dto.response.WebPushConfigResponseDto;
import com.gyote.silvercare.notification.command.application.WebPushSubscriptionCommandService;
import com.gyote.silvercare.notification.infrastructure.WebPushGateway;
import com.gyote.silvercare.user.query.application.UserQueryService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/push")
public class WebPushSubscriptionApiController {
    private final WebPushGateway gateway;
    private final WebPushSubscriptionCommandService subscriptions;
    private final UserQueryService users;
    private final com.gyote.silvercare.notification.query.application
                    .WebPushSubscriptionQueryService
            queries;
    private final com.gyote.silvercare.notification.api.mapper.WebPushSubscriptionResponseMapper
            mapper;

    public WebPushSubscriptionApiController(
            WebPushGateway g,
            WebPushSubscriptionCommandService s,
            UserQueryService u,
            com.gyote.silvercare.notification.query.application.WebPushSubscriptionQueryService q,
            com.gyote.silvercare.notification.api.mapper.WebPushSubscriptionResponseMapper m) {
        gateway = g;
        subscriptions = s;
        users = u;
        queries = q;
        mapper = m;
    }

    /** 브라우저 알림 사용 가능 여부와 VAPID 공개키를 반환한다. */
    @GetMapping("/config")
    public WebPushConfigResponseDto config() {
        return new WebPushConfigResponseDto(gateway.enabled(), gateway.publicKey());
    }

    /** 브라우저에서 명시적으로 허용한 구독을 현재 역할에 등록한다. */
    @PostMapping("/subscriptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void subscribe(
            @AuthenticationPrincipal OAuth2User principal,
            @Valid @RequestBody WebPushSubscriptionRequestDto request) {
        subscriptions.subscribe(
                actor(principal),
                request.endpoint(),
                request.keys().p256dh(),
                request.keys().auth());
    }

    /** 현재 역할 계정에 등록한 브라우저 알림을 끈다. */
    @DeleteMapping("/subscriptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(
            @AuthenticationPrincipal OAuth2User principal,
            @Valid @RequestBody WebPushUnsubscribeRequestDto request) {
        subscriptions.unsubscribe(actor(principal), request.endpoint());
    }

    /** 구독 주소가 로그의 쿼리 문자열에 남지 않도록 본문으로 받아 현재 역할의 구독 여부만 반환한다. */
    @PostMapping("/subscriptions/check")
    public com.gyote.silvercare.notification.api.dto.response.WebPushSubscriptionStateResponseDto
            state(
                    @AuthenticationPrincipal OAuth2User principal,
                    @Valid @RequestBody WebPushUnsubscribeRequestDto request) {
        return mapper.toResponse(queries.state(actor(principal), request.endpoint()));
    }

    private UUID actor(OAuth2User principal) {
        Object id = principal.getAttribute("id");
        return users.requireByKakaoId(String.valueOf(id)).getId();
    }
}
