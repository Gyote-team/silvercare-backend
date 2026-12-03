package com.gyote.silvercare.global.auth.oauth;

import com.gyote.silvercare.user.command.application.UserAccountService;
import com.gyote.silvercare.user.domain.User;
import com.gyote.silvercare.user.domain.UserRole;
import com.gyote.silvercare.user.domain.UserStatus;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SocialOAuth2UserServiceTest {
    private final UserAccountService accounts = mock(UserAccountService.class);
    private final KakaoOAuth2UserService service = new KakaoOAuth2UserService(accounts);

    private User account() {
        User user = new User(); user.setId(UUID.randomUUID()); user.setName("이용자");
        user.setRole(UserRole.PENDING); user.setStatus(UserStatus.ACTIVE); return user;
    }

    @Test void naverUsesNamespacedIdentityAndSupportsDeclinedNickname() {
        when(accounts.loginOrRegister("naver:123", "이용자")).thenReturn(account());
        var input = new DefaultOAuth2User(List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of("response", Map.of("id", "123")), "response");
        var principal = service.toPrincipal("naver", input);
        assertThat(principal.<String>getAttribute("id")).isEqualTo("naver:123");
        assertThat(principal.<String>getAttribute("role")).isEqualTo("PENDING");
    }

    @Test void googleKeepsVerifiedIdTokenAndMapsSubjectToInternalIdentity() {
        when(accounts.loginOrRegister("google:123", "홍길동")).thenReturn(account());
        var token = new OidcIdToken("verified-token", Instant.now(), Instant.now().plusSeconds(300),
                Map.of("sub", "123", "name", "홍길동"));
        var principal = service.toOidcPrincipal(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_USER")), token));
        assertThat(principal.getIdToken()).isSameAs(token);
        assertThat(principal.<String>getAttribute("id")).isEqualTo("google:123");
        assertThat(principal.getSubject()).isEqualTo("123");
    }

    @Test void sameProviderSubjectCannotCollideWithOtherProviderOrRoleSuffix() {
        assertThat(KakaoOAuth2UserService.socialIdentity("google", "123"))
                .isNotEqualTo(KakaoOAuth2UserService.socialIdentity("naver", "123"));
        assertThatThrownBy(() -> KakaoOAuth2UserService.socialIdentity("naver", "123#PATIENT"))
                .isInstanceOf(OAuth2AuthenticationException.class);
        assertThatThrownBy(() -> KakaoOAuth2UserService.socialIdentity("naver", ""))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test void lockedAccountCannotGetOAuthPrincipal() {
        User locked=account(); locked.setStatus(UserStatus.LOCKED);
        when(accounts.loginOrRegister("naver:123", "이용자")).thenReturn(locked);
        var input = new DefaultOAuth2User(List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of("response", Map.of("id", "123")), "response");
        assertThatThrownBy(() -> service.toPrincipal("naver", input))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }
}
