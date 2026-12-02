package com.gyote.silvercare.global.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.security.oauth2.client.OAuth2ClientProperties;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse;
import org.springframework.util.MultiValueMap;
import static org.assertj.core.api.Assertions.*;

class SocialClientRegistrationConfigTest {
    private OAuth2ClientProperties properties() {
        var props=new OAuth2ClientProperties();
        var registration=new OAuth2ClientProperties.Registration();
        registration.setProvider("kakao"); registration.setClientId("kakao-test");
        registration.setAuthorizationGrantType("authorization_code");
        registration.setRedirectUri("{baseUrl}/login/oauth2/code/{registrationId}");
        var provider=new OAuth2ClientProperties.Provider();
        provider.setAuthorizationUri("https://kauth.kakao.com/oauth/authorize");
        provider.setTokenUri("https://kauth.kakao.com/oauth/token");
        provider.setUserInfoUri("https://kapi.kakao.com/v2/user/me"); provider.setUserNameAttribute("id");
        props.getRegistration().put("kakao",registration); props.getProvider().put("kakao",provider);
        return props;
    }

    @Test void missingSecretsDoNotAdvertiseProvidersOrBreakKakao() {
        var clients=new SocialClientRegistrationConfig().clientRegistrationRepository(properties(),"naver", "", "", "");
        assertThat(SocialClientRegistrationConfig.ready(clients,"kakao")).isTrue();
        assertThat(SocialClientRegistrationConfig.ready(clients,"naver")).isFalse();
        assertThat(SocialClientRegistrationConfig.ready(clients,"google")).isFalse();
    }

    @Test void configuredProvidersUseOwnCallbacksAndGoogleOidcScopes() {
        var clients=new SocialClientRegistrationConfig().clientRegistrationRepository(properties(),"naver-id", "naver-secret", "google-id", "google-secret");
        assertThat(clients.findByRegistrationId("google").getScopes()).containsExactlyInAnyOrder("openid","profile");
        var request=new MockHttpServletRequest("GET","/oauth2/authorization/naver");
        request.setScheme("https"); request.setServerName("silvercare-gyote.duckdns.org"); request.setServerPort(443);
        var resolver=new DefaultOAuth2AuthorizationRequestResolver(clients,"/oauth2/authorization");
        var authorization=resolver.resolve(request,"naver");
        assertThat(authorization.getRedirectUri()).isEqualTo("https://silvercare-gyote.duckdns.org/login/oauth2/code/naver");
        assertThat(authorization.getState()).isNotBlank();
        var appResolver=SecurityConfig.kakaoAuthorizationRequestResolver(clients);
        assertThat(appResolver.resolve(request,"kakao").getAdditionalParameters()).containsEntry("prompt","login");
        assertThat(appResolver.resolve(request,"google").getAdditionalParameters()).doesNotContainKey("prompt");
        assertThat(appResolver.resolve(request,"naver").getAdditionalParameters()).doesNotContainKey("prompt");
    }

    @Test void naverTokenExchangeRetainsStateWithoutChangingGoogleRequests() {
        var clients=new SocialClientRegistrationConfig().clientRegistrationRepository(properties(),"naver-id", "naver-secret", "google-id", "google-secret");
        for (String provider : new String[]{"naver","google"}) {
            var registration=clients.findByRegistrationId(provider);
            String callback="https://silvercare-gyote.duckdns.org/login/oauth2/code/"+provider;
            var request=OAuth2AuthorizationRequest.authorizationCode()
                    .authorizationUri(registration.getProviderDetails().getAuthorizationUri())
                    .clientId(registration.getClientId()).redirectUri(callback).state("original-state").build();
            var response=OAuth2AuthorizationResponse.success("one-use-code").redirectUri(callback).state("original-state").build();
            var grant=new OAuth2AuthorizationCodeGrantRequest(registration,new OAuth2AuthorizationExchange(request,response));
            var body=(MultiValueMap<?,?>) SecurityConfig.socialTokenRequestConverter().convert(grant).getBody();
            assertThat(body.get("code")).isEqualTo(java.util.List.of("one-use-code"));
            assertThat(body.get("state")).isEqualTo("naver".equals(provider) ? java.util.List.of("original-state") : null);
        }
    }
}
