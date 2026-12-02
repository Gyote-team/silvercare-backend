package com.gyote.silvercare.global.config;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import java.util.Locale;
import java.util.Set;

/** NAVER can return OAuth errors with HTTP 200; never interpret them as access tokens. */
final class NaverTokenResponseGuard {
    private static final Set<String> CODES = Set.of("invalid_request", "invalid_client", "invalid_grant", "unauthorized_client", "unsupported_grant_type");

    static void check(JsonNode body) {
        if (!body.hasNonNull("error")) return;
        String code=body.path("error").asText();
        if (!CODES.contains(code)) code="provider_error";
        String description=body.path("error_description").asText("").toLowerCase(Locale.ROOT);
        String hint="";
        // Only fixed diagnostic labels reach logs; no raw provider text or tokens.
        for (String word : new String[]{"client_secret","client_id","state","redirect_uri","session","expired","code"}) {
            if (description.contains(word)) { hint="_"+word; break; }
        }
        throw new OAuth2AuthorizationException(new OAuth2Error("naver_"+code+hint));
    }
}
