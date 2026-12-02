package com.gyote.silvercare.user.api.dto.response;

public record AuthConfigResponse(boolean kakaoReady, boolean demoLogin, boolean naverReady, boolean googleReady) {
}
