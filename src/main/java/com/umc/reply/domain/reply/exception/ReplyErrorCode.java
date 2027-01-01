package com.umc.reply.domain.reply.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ReplyErrorCode implements ErrorCode {
    NOT_FOUND(HttpStatus.NOT_FOUND, "REPLY_NOT_FOUND", "답글을 찾을 수 없습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
