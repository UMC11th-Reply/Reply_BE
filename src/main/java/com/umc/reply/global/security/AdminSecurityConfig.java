package com.umc.reply.global.security;

import com.umc.reply.domain.admin.auth.dto.AdminSessionResponse;
import com.umc.reply.domain.admin.auth.service.AdminAccountService;
import com.umc.reply.domain.admin.auth.service.AdminLoginLimiter;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.response.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Configuration
public class AdminSecurityConfig {

    private static final String AUTH = "/api/v1/admin/auth";
    private static final String LOGIN_PAGE = "/admin/login.html";
    private static final String PASSWORD_PAGE = "/admin/change-password.html";

    @Bean
    PasswordEncoder adminPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Order(1)
    SecurityFilterChain adminSecurityFilterChain(
            HttpSecurity http,
            AdminAccountService accounts,
            AdminLoginLimiter loginLimiter,
            PasswordEncoder adminPasswordEncoder,
            JsonMapper jsonMapper)
            throws Exception {
        var provider = new LimitedAuthenticationProvider(accounts::loadUser, loginLimiter);
        provider.setPasswordEncoder(adminPasswordEncoder);

        return http.securityMatcher("/admin", "/admin/**", "/api/v1/admin/**")
                .authenticationProvider(provider)
                .requestCache(cache -> cache.disable())
                .authorizeHttpRequests(auth ->
                        auth.requestMatchers(
                                        HttpMethod.GET,
                                        LOGIN_PAGE,
                                        "/admin/assets/**",
                                        AUTH + "/csrf")
                                .permitAll()
                                .requestMatchers(HttpMethod.POST, AUTH + "/login")
                                .permitAll()
                                .requestMatchers(HttpMethod.GET, AUTH + "/session")
                                .hasAnyAuthority(
                                        AdminAccountService.TEMP_ADMIN, AdminAccountService.ADMIN)
                                .requestMatchers(HttpMethod.GET, PASSWORD_PAGE)
                                .hasAuthority(AdminAccountService.TEMP_ADMIN)
                                .requestMatchers(HttpMethod.POST, AUTH + "/password")
                                .hasAuthority(AdminAccountService.TEMP_ADMIN)
                                .anyRequest()
                                .hasAuthority(AdminAccountService.ADMIN))
                .formLogin(form ->
                        form.loginPage(LOGIN_PAGE)
                                .loginProcessingUrl(AUTH + "/login")
                                .usernameParameter("loginId")
                                .successHandler((request, response, authentication) ->
                                        write(
                                                jsonMapper,
                                                response,
                                                HttpStatus.OK,
                                                ApiResponse.ok(
                                                        AdminSessionResponse.of(authentication))))
                                .failureHandler((request, response, failure) -> {
                                    CommonErrorCode errorCode =
                                            failure instanceof LockedException
                                                    ? CommonErrorCode.TOO_MANY_REQUESTS
                                                    : CommonErrorCode.UNAUTHORIZED;
                                    // 아이디 칸에 비밀번호를 잘못 넣을 수 있어 입력값은 남기지 않는다.
                                    log.warn(
                                            "관리자 로그인 실패: ip={}, code={}",
                                            request.getRemoteAddr(),
                                            errorCode.getCode());
                                    write(
                                            jsonMapper,
                                            response,
                                            errorCode.getStatus(),
                                            ApiResponse.failure(errorCode));
                                }))
                .logout(logout ->
                        logout.logoutUrl(AUTH + "/logout")
                                .logoutSuccessHandler(
                                        new HttpStatusReturningLogoutSuccessHandler(
                                                HttpStatus.NO_CONTENT)))
                .exceptionHandling(handler ->
                        handler.authenticationEntryPoint(
                                        (request, response, failure) -> {
                                            if (request.getRequestURI()
                                                    .startsWith(
                                                            request.getContextPath() + "/api/")) {
                                                write(
                                                        jsonMapper,
                                                        response,
                                                        HttpStatus.UNAUTHORIZED,
                                                        ApiResponse.failure(
                                                                CommonErrorCode.UNAUTHORIZED));
                                            } else {
                                                response.sendRedirect(
                                                        request.getContextPath() + LOGIN_PAGE);
                                            }
                                        })
                                .accessDeniedHandler((request, response, failure) -> {
                                    if (request.getRequestURI()
                                            .startsWith(request.getContextPath() + "/admin")) {
                                        var authentication =
                                                SecurityContextHolder.getContext()
                                                        .getAuthentication();
                                        if (authentication != null
                                                && authentication.isAuthenticated()) {
                                            String page =
                                                    AdminSessionResponse.of(authentication).temp()
                                                            ? PASSWORD_PAGE
                                                            : "/admin/";
                                            response.sendRedirect(request.getContextPath() + page);
                                            return;
                                        }
                                    }
                                    write(
                                            jsonMapper,
                                            response,
                                            HttpStatus.FORBIDDEN,
                                            ApiResponse.failure(CommonErrorCode.FORBIDDEN));
                                }))
                .build();
    }

    private static class LimitedAuthenticationProvider extends DaoAuthenticationProvider {

        private final AdminLoginLimiter limiter;

        LimitedAuthenticationProvider(UserDetailsService users, AdminLoginLimiter limiter) {
            super(users);
            this.limiter = limiter;
        }

        @Override
        public Authentication authenticate(Authentication authentication) {
            String loginId = authentication.getName();
            String ip = ((WebAuthenticationDetails) authentication.getDetails()).getRemoteAddress();
            if (!limiter.tryAttempt(loginId, ip)) {
                throw new LockedException("관리자 로그인 시도 횟수를 초과했습니다.");
            }
            Authentication result = super.authenticate(authentication);
            limiter.reset(loginId, ip);
            return result;
        }
    }

    private static void write(
            JsonMapper mapper, HttpServletResponse response, HttpStatus status, ApiResponse<?> body)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(mapper.writeValueAsString(body));
    }
}
