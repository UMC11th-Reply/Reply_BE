package com.umc.reply.global.security;

import com.umc.reply.domain.auth.exception.AuthErrorCode;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.exception.ErrorCode;
import com.umc.reply.global.response.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

/** 요청마다 accessToken의 서명과 만료를 확인하는 보안 설정. */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String DEV_TOKEN_PATH = "/api/v1/dev/token";
    private static final String SOCIAL_LOGIN_PATH = "/api/v1/auth/social-login";
    private static final String REISSUE_PATH = "/api/v1/auth/token/reissue";
    private static final Set<String> TOKEN_PATHS =
            Set.of(DEV_TOKEN_PATH, SOCIAL_LOGIN_PATH, REISSUE_PATH);
    private static final String AD_CALLBACK_PATH = "/api/v1/ads/rewards/callback";
    private static final String[] PUBLIC_PATHS = {
        "/actuator/health",
        "/swagger-ui.html",
        "/swagger-ui/**",
        "/v3/api-docs/**",
        DEV_TOKEN_PATH,
        SOCIAL_LOGIN_PATH,
        REISSUE_PATH,
        AD_CALLBACK_PATH
    };

    private final JsonMapper jsonMapper;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth ->
                        auth.requestMatchers(PUBLIC_PATHS).permitAll().anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(Customizer.withDefaults())
                                .bearerTokenResolver(bearerTokenResolver())
                                .authenticationEntryPoint(
                                        (request, response, e) -> write(response, toErrorCode(e))))
                .exceptionHandling(handler ->
                        handler.authenticationEntryPoint((request, response, e) ->
                                        write(response, CommonErrorCode.UNAUTHORIZED))
                                .accessDeniedHandler((request, response, e) ->
                                        write(response, CommonErrorCode.FORBIDDEN)))
                .build();
    }

    @Bean
    public SecretKey jwtSecretKey(@Value("${reply.jwt.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET은 32바이트 이상이어야 합니다.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return NimbusJwtEncoder.withSecretKey(jwtSecretKey).build();
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtSecretKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey).build();
        decoder.setJwtValidator(this::validate);
        return decoder;
    }

    /** 회원 번호와 만료 시각이 있는지, 지금 쓸 수 있는 토큰인지 확인한다. */
    private OAuth2TokenValidatorResult validate(Jwt jwt) {
        Instant now = Instant.now();
        boolean hasMemberId =
                jwt.getSubject() != null && jwt.getSubject().matches("[1-9][0-9]{0,17}");
        boolean notStarted = jwt.getNotBefore() != null && now.isBefore(jwt.getNotBefore());
        if (!hasMemberId || jwt.getExpiresAt() == null || notStarted) {
            return failure(CommonErrorCode.UNAUTHORIZED);
        }
        return now.isBefore(jwt.getExpiresAt())
                ? OAuth2TokenValidatorResult.success()
                : failure(AuthErrorCode.TOKEN_EXPIRED);
    }

    private OAuth2TokenValidatorResult failure(ErrorCode errorCode) {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error(errorCode.getCode()));
    }

    /** 만료된 토큰만 재발급 대상으로 구분한다. */
    private ErrorCode toErrorCode(AuthenticationException e) {
        boolean expired =
                e.getCause() instanceof JwtValidationException cause
                        && cause.getErrors().stream()
                                .anyMatch(error ->
                                        AuthErrorCode.TOKEN_EXPIRED
                                                .getCode()
                                                .equals(error.getErrorCode()));
        return expired ? AuthErrorCode.TOKEN_EXPIRED : CommonErrorCode.UNAUTHORIZED;
    }

    /** 토큰을 새로 받는 요청에는 만료된 토큰이 붙어 있어도 무시한다. */
    private BearerTokenResolver bearerTokenResolver() {
        BearerTokenResolver resolver = new DefaultBearerTokenResolver();
        return request ->
                TOKEN_PATHS.contains(request.getRequestURI()) ? null : resolver.resolve(request);
    }

    private void write(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(ApiResponse.failure(errorCode)));
    }
}
