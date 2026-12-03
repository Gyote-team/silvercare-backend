package com.gyote.silvercare.global.auth.oauth;

import com.gyote.silvercare.user.command.application.UserAccountService;
import com.gyote.silvercare.user.domain.User;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import com.gyote.silvercare.user.domain.UserStatus;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class KakaoOAuth2UserService extends DefaultOAuth2UserService {

    private final UserAccountService accounts;

    public KakaoOAuth2UserService(UserAccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oauthUser = super.loadUser(userRequest);
        return toPrincipal(userRequest.getClientRegistration().getRegistrationId(), oauthUser);
    }

    OAuth2User toPrincipal(String provider, OAuth2User oauthUser) {
        String identity;
        String name;
        if ("kakao".equals(provider)) {
            identity = kakaoId(oauthUser);
            name = nickname(oauthUser);
        } else if ("naver".equals(provider)) {
            Object response = oauthUser.getAttribute("response");
            if (!(response instanceof Map<?, ?> profile)) {
                throw new OAuth2AuthenticationException("invalid_user_info");
            }
            identity = socialIdentity("naver", profile.get("id"));
            name = displayName(profile.get("nickname"), profile.get("name"));
        } else {
            throw new OAuth2AuthenticationException("unsupported_provider");
        }
        User user = account(identity, name);

        Map<String, Object> attributes = new HashMap<>(oauthUser.getAttributes());
        attributes.put("id", identity);
        attributes.put("userId", user.getId().toString());
        attributes.put("displayName", user.getName());
        attributes.put("role", user.getRole().name());

        return new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())),
                attributes,
                "id"
        );
    }

    public OidcUser loadOidcUser(OidcUserRequest request) {
        // Spring validates the ID token signature, issuer, audience and nonce.
        OidcUser verified = new OidcUserService().loadUser(request);
        return toOidcPrincipal(verified);
    }

    OidcUser toOidcPrincipal(OidcUser verified) {
        String identity = socialIdentity("google", verified.getSubject());
        User user = account(identity, displayName(verified.getFullName(), null));
        Map<String, Object> attributes = new HashMap<>(verified.getAttributes());
        attributes.put("id", identity);
        attributes.put("userId", user.getId().toString());
        attributes.put("displayName", user.getName());
        attributes.put("role", user.getRole().name());
        return new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())),
                verified.getIdToken(), new OidcUserInfo(attributes), "id");
    }

    private User account(String identity, String name) {
        User user = accounts.loginOrRegister(identity, name);
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new OAuth2AuthenticationException("account_unavailable");
        }
        return user;
    }

    static String socialIdentity(String provider, Object subject) {
        if (!(subject instanceof String id) || id.isBlank() || id.length() > 225
                || id.contains("#") || id.contains(":")) {
            throw new OAuth2AuthenticationException("invalid_user_id");
        }
        // Keep existing Kakao IDs intact. Never merge accounts using an email address.
        return provider + ":" + id;
    }

    private static String displayName(Object preferred, Object fallback) {
        String name = preferred instanceof String text && !text.isBlank() ? text
                : fallback instanceof String text && !text.isBlank() ? text : "이용자";
        name = name.trim();
        return name.substring(0, Math.min(name.length(), 100));
    }

    static String kakaoId(OAuth2User oauthUser) {
        Object id = oauthUser.getAttributes().get("id");
        if (id == null) {
            throw new OAuth2AuthenticationException("kakao_id가 없습니다");
        }
        return String.valueOf(id);
    }

    @SuppressWarnings("unchecked")
    static String nickname(OAuth2User oauthUser) {
        Object properties = oauthUser.getAttribute("properties");
        if (properties instanceof Map<?, ?> map && map.get("nickname") != null) {
            return String.valueOf(map.get("nickname"));
        }
        Object account = oauthUser.getAttribute("kakao_account");
        if (account instanceof Map<?, ?> accountMap) {
            Object profile = accountMap.get("profile");
            if (profile instanceof Map<?, ?> profileMap && profileMap.get("nickname") != null) {
                return String.valueOf(profileMap.get("nickname"));
            }
        }
        return "이용자";
    }
}
