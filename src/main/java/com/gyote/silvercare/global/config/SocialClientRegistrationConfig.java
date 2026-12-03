package com.gyote.silvercare.global.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.security.oauth2.client.OAuth2ClientProperties;
import org.springframework.boot.autoconfigure.security.oauth2.client.OAuth2ClientPropertiesMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

import java.util.ArrayList;

@Configuration
@EnableConfigurationProperties(OAuth2ClientProperties.class)
public class SocialClientRegistrationConfig {
    @Bean
    ClientRegistrationRepository clientRegistrationRepository(
            OAuth2ClientProperties properties,
            @Value("${NAVER_CLIENT_ID:}") String naverId,
            @Value("${NAVER_CLIENT_SECRET:}") String naverSecret,
            @Value("${GOOGLE_CLIENT_ID:}") String googleId,
            @Value("${GOOGLE_CLIENT_SECRET:}") String googleSecret) {
        var registrations = new ArrayList<>(new OAuth2ClientPropertiesMapper(properties)
                .asClientRegistrations().values());
        if (present(naverId) && present(naverSecret)) {
            registrations.add(ClientRegistration.withRegistrationId("naver")
                    .clientId(naverId.trim()).clientSecret(naverSecret.trim())
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                    .authorizationUri("https://nid.naver.com/oauth2.0/authorize")
                    .tokenUri("https://nid.naver.com/oauth2.0/token")
                    .userInfoUri("https://openapi.naver.com/v1/nid/me")
                    .userNameAttributeName("response").clientName("Naver").build());
        }
        if (present(googleId) && present(googleSecret)) {
            registrations.add(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                    .clientId(googleId.trim()).clientSecret(googleSecret.trim())
                    .scope("openid", "profile")
                    .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}").build());
        }
        return new InMemoryClientRegistrationRepository(registrations);
    }

    public static boolean ready(ClientRegistrationRepository clients, String provider) {
        ClientRegistration registration = clients.findByRegistrationId(provider);
        return registration != null && present(registration.getClientId());
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank() && !"unset".equalsIgnoreCase(value.trim());
    }
}
