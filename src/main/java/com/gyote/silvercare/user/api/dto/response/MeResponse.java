package com.gyote.silvercare.user.api.dto.response;

import com.gyote.silvercare.user.domain.User;

import java.time.Instant;

/**
 * 로그인한 사용자 정보.
 * loginProvider는 인증 공급자 또는 시연용 계정인 DEMO이고, createdAt은 가입 시각이다.
 */
public record MeResponse(
        String id,
        String name,
        String role,
        String status,
        String inviteCode,
        String loginProvider,
        Instant createdAt
) {

    public static MeResponse of(User user, String displayInviteCode) {
        return new MeResponse(
                user.getId().toString(),
                user.getName(),
                user.getRole().name(),
                user.getStatus().name(),
                displayInviteCode,
                loginProvider(user),
                user.getCreatedAt()
        );
    }

    private static String loginProvider(User user) {
        if (user.isDemoAccount()) return "DEMO";
        String identity = user.getKakaoId();
        if (identity != null && identity.startsWith("naver:")) return "NAVER";
        if (identity != null && identity.startsWith("google:")) return "GOOGLE";
        return "KAKAO";
    }
}
