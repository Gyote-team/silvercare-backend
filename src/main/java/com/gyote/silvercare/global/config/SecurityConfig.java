package com.gyote.silvercare.global.config;

import com.gyote.silvercare.global.auth.application.AuthCookieService;
import com.gyote.silvercare.global.auth.oauth.KakaoLoginSuccessHandler;
import com.gyote.silvercare.global.auth.oauth.KakaoOAuth2UserService;
import com.gyote.silvercare.global.auth.security.JwtAuthFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.endpoint.DefaultAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequestEntityConverter;
import org.springframework.util.LinkedMultiValueMap;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.web.client.RestTemplate;
import java.util.List;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    private final KakaoOAuth2UserService kakaoOAuth2UserService;
    private final KakaoLoginSuccessHandler kakaoLoginSuccessHandler;
    private final JwtAuthFilter jwtAuthFilter;
    private final AuthCookieService authCookies;
    private final FrontendOrigin frontend;

    public SecurityConfig(
            KakaoOAuth2UserService kakaoOAuth2UserService,
            KakaoLoginSuccessHandler kakaoLoginSuccessHandler,
            JwtAuthFilter jwtAuthFilter,
            AuthCookieService authCookies,
            FrontendOrigin frontend
    ) {
        this.kakaoOAuth2UserService = kakaoOAuth2UserService;
        this.kakaoLoginSuccessHandler = kakaoLoginSuccessHandler;
        this.jwtAuthFilter = jwtAuthFilter;
        this.authCookies = authCookies;
        this.frontend = frontend;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ClientRegistrationRepository clients
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(
                                "/", "/login", "/home", "/role", "/terms", "/privacy",
                                "/api/auth/config", "/api/demo/login", "/logout",
                                "/oauth2/**", "/login/oauth2/**", "/error"
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST, "/internal/notifications/medication").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/care-relations").hasRole("CAREGIVER")
                        .requestMatchers(HttpMethod.POST, "/api/care-relations/*/accept").hasRole("PATIENT")
                        .requestMatchers(HttpMethod.POST, "/api/care-relations/*/reject").hasRole("PATIENT")
                        .requestMatchers(HttpMethod.DELETE, "/api/care-relations/*/request").hasRole("CAREGIVER")
                        .requestMatchers(HttpMethod.DELETE, "/api/care-relations/*").hasAnyRole("PATIENT", "CAREGIVER")
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, exception) -> {
                    String uri = request.getRequestURI();
                    if (uri != null && uri.startsWith("/api/")) {
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                        response.setContentType("application/json;charset=UTF-8");
                        response.getWriter().write("{\"error\":\"unauthorized\"}");
                        return;
                    }
                    response.sendRedirect(frontend.path("/login"));
                }))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .oauth2Login(oauth -> oauth
                        .loginPage(frontend.path("/login"))
                        .authorizationEndpoint(endpoint ->
                                endpoint.authorizationRequestResolver(kakaoAuthorizationRequestResolver(clients)))
                        .successHandler(kakaoLoginSuccessHandler)
                        .tokenEndpoint(endpoint -> endpoint.accessTokenResponseClient(socialTokenResponseClient()))
                        .userInfoEndpoint(user -> user.userService(kakaoOAuth2UserService)
                                .oidcUserService(kakaoOAuth2UserService::loadOidcUser))
                        .failureHandler((request, response, exception) -> {
                            String code = exception instanceof OAuth2AuthenticationException oauthError
                                    ? oauthError.getError().getErrorCode() : exception.getClass().getSimpleName();
                            log.warn("소셜 로그인 실패: {}", code.replaceAll("[^A-Za-z0-9_]", ""));
                            response.sendRedirect(frontend.path("/login?error=" + loginError(exception)));
                        })
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessHandler((request, response, authentication) ->
                                response.setStatus(HttpServletResponse.SC_NO_CONTENT))
                        .deleteCookies("SILVERCARE_SESSION", "SILVERCARE_TOKEN")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .addLogoutHandler((request, response, authentication) -> authCookies.clear(response))
                );
        return http.build();
    }

    static OAuth2AuthorizationRequestResolver kakaoAuthorizationRequestResolver(
            ClientRegistrationRepository clients
    ) {
        DefaultOAuth2AuthorizationRequestResolver resolver =
                new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
        resolver.setAuthorizationRequestCustomizer(customizer ->
                customizer.attributes(attributes -> {
                    if ("kakao".equals(attributes.get("registration_id"))) {
                        customizer.additionalParameters(params -> params.put("prompt", "login"));
                    }
                }));
        return resolver;
    }

    static String loginError(Exception exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof OAuth2AuthenticationException oauth) {
                String code = oauth.getError().getErrorCode();
                if ("access_denied".equals(code)) {
                    return "canceled";
                }
            }
            current = current.getCause();
        }
        return "fail";
    }

    static OAuth2AuthorizationCodeGrantRequestEntityConverter socialTokenRequestConverter() {
        var converter = new OAuth2AuthorizationCodeGrantRequestEntityConverter();
        converter.addParametersConverter(request -> {
            var parameters = new LinkedMultiValueMap<String, String>();
            // NAVER requires the original state in the token exchange as well.
            if ("naver".equals(request.getClientRegistration().getRegistrationId())) {
                parameters.add("state", request.getAuthorizationExchange().getAuthorizationRequest().getState());
            }
            return parameters;
        });
        return converter;
    }

    private static DefaultAuthorizationCodeTokenResponseClient socialTokenResponseClient() {
        var client = new DefaultAuthorizationCodeTokenResponseClient();
        client.setRequestEntityConverter(socialTokenRequestConverter());
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(15000);
        factory.setReadTimeout(30000);
        var rest = new RestTemplate(List.of(new FormHttpMessageConverter(), new OAuth2AccessTokenResponseHttpMessageConverter()));
        rest.setRequestFactory(new BufferingClientHttpRequestFactory(factory));
        rest.setErrorHandler(new OAuth2ErrorResponseErrorHandler());
        rest.getInterceptors().add((request, body, execution) -> {
            var response=execution.execute(request,body);
            if ("nid.naver.com".equals(request.getURI().getHost()) && response.getStatusCode().is2xxSuccessful()) {
                try {
                    NaverTokenResponseGuard.check(new ObjectMapper().readTree(response.getBody()));
                } catch (org.springframework.security.oauth2.core.OAuth2AuthorizationException error) {
                    response.close();
                    throw error;
                }
            }
            return response;
        });
        client.setRestOperations(rest);
        return client;
    }
}
