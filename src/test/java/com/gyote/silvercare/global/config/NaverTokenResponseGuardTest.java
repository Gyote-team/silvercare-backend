package com.gyote.silvercare.global.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import static org.assertj.core.api.Assertions.*;

class NaverTokenResponseGuardTest {
    @Test void rejectsHttp200ProviderErrorWithoutLeakingDescription() throws Exception {
        var body=new ObjectMapper().readTree("{\"error\":\"invalid_request\",\"error_description\":\"Missing state: secret-should-not-be-logged\"}");
        assertThatThrownBy(() -> NaverTokenResponseGuard.check(body))
                .isInstanceOf(OAuth2AuthorizationException.class)
                .hasMessageContaining("naver_invalid_request_state")
                .hasMessageNotContaining("secret-should-not-be-logged");
    }
    @Test void leavesSuccessfulTokenResponseUntouched() throws Exception {
        var body=new ObjectMapper().readTree("{\"access_token\":\"test-only-token\",\"token_type\":\"bearer\"}");
        assertThatCode(() -> NaverTokenResponseGuard.check(body)).doesNotThrowAnyException();
    }
}
