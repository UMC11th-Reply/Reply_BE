package com.umc.reply.domain.usage.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum UsageErrorCode implements ErrorCode {
    LIMIT_EXCEEDED(HttpStatus.CONFLICT, "USAGE_LIMIT_EXCEEDED", "이번 달 무료 AI 답글을 모두 사용했습니다."),
    AD_SIGNATURE_INVALID(HttpStatus.BAD_REQUEST, "AD_SIGNATURE_INVALID", "광고사 서명이 올바르지 않습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
