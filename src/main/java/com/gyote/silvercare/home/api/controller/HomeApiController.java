package com.gyote.silvercare.home.api.controller;

import com.gyote.silvercare.home.api.dto.response.*;
import com.gyote.silvercare.home.api.mapper.HomeResponseMapper;
import com.gyote.silvercare.home.query.application.HomeQueryService;
import com.gyote.silvercare.user.query.application.UserQueryService;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/home")
public class HomeApiController {
    private final HomeQueryService homes;
    private final HomeResponseMapper mapper;
    private final UserQueryService users;

    public HomeApiController(
            HomeQueryService homes, HomeResponseMapper mapper, UserQueryService users) {
        this.homes = homes;
        this.mapper = mapper;
        this.users = users;
    }

    /** 인증된 개인 자신의 홈만 반환한다. 대상 ID는 받지 않는다. */
    @GetMapping("/patient")
    public PatientHomeResponseDto patient(@AuthenticationPrincipal OAuth2User principal) {
        return mapper.toResponse(homes.patient(users.requireByKakaoId(kakaoId(principal))));
    }

    /** 인증된 보호자의 현재 ACTIVE 개인 요약만 반환한다. */
    @GetMapping("/caregiver")
    public CaregiverHomeResponseDto caregiver(@AuthenticationPrincipal OAuth2User principal) {
        return mapper.toResponse(homes.caregiver(users.requireByKakaoId(kakaoId(principal))));
    }

    private String kakaoId(OAuth2User principal) {
        Object id = principal.getAttribute("id");
        return String.valueOf(id);
    }
}
