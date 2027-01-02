package com.umc.reply.domain.auth.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AuthErrorCode implements ErrorCode {
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "AUTH_TOKEN_EXPIRED", "로그인 시간이 만료되었습니다."),
    REFRESH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "AUTH_REFRESH_TOKEN_INVALID", "다시 로그인해 주세요."),
    SOCIAL_TOKEN_INVALID(
            HttpStatus.UNAUTHORIZED, "AUTH_SOCIAL_TOKEN_INVALID", "소셜 로그인을 확인하지 못했습니다."),
    SOCIAL_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE,
            "AUTH_SOCIAL_UNAVAILABLE",
            "지금은 소셜 로그인을 할 수 없습니다. 잠시 뒤 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
