package com.umc.reply.global.security;

import com.umc.reply.domain.auth.exception.AuthErrorCode;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.exception.ErrorCode;
import com.umc.reply.global.response.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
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
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

/** 요청마다 accessToken의 서명과 만료를 확인하는 보안 설정. */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String[] PUBLIC_PATHS = {
        "/actuator/health",
        "/swagger-ui.html",
        "/swagger-ui/**",
        "/v3/api-docs/**",
        "/api/v1/dev/token"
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
    public JwtEncoder jwtEncoder(@Value("${reply.jwt.secret}") String secret) {
        return NimbusJwtEncoder.withSecretKey(toKey(secret)).build();
    }

    @Bean
    public JwtDecoder jwtDecoder(@Value("${reply.jwt.secret}") String secret) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(toKey(secret)).build();
        // 만료 시각만 검사한다. 앱과 서버의 시계 차이를 봐주지 않는다.
        decoder.setJwtValidator(new JwtTimestampValidator(Duration.ZERO));
        return decoder;
    }

    private SecretKey toKey(String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET은 32바이트 이상이어야 합니다.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    /** 서명은 맞지만 만료된 토큰만 재발급 대상으로 구분한다. */
    private ErrorCode toErrorCode(AuthenticationException e) {
        return e.getCause() instanceof JwtValidationException
                ? AuthErrorCode.TOKEN_EXPIRED
                : CommonErrorCode.UNAUTHORIZED;
    }

    private void write(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(ApiResponse.failure(errorCode)));
    }
}
