package com.umc.reply.domain.member.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TermsErrorCode implements ErrorCode {
    REQUIRED_TERMS_MISSING(
            HttpStatus.BAD_REQUEST, "MEMBER_REQUIRED_TERMS_MISSING", "필수 약관에 모두 동의해 주세요."),
    TERMS_NOT_FOUND(HttpStatus.NOT_FOUND, "TERMS_NOT_FOUND", "지금 쓰는 약관이 아닙니다. 약관을 다시 불러와 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
