package com.umc.reply.domain.store.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum NoticeErrorCode implements ErrorCode {
    NOT_FOUND(HttpStatus.NOT_FOUND, "NOTICE_NOT_FOUND", "공지를 찾을 수 없습니다."),
    LIMIT_EXCEEDED(HttpStatus.CONFLICT, "NOTICE_LIMIT_EXCEEDED", "공지는 10개까지 등록할 수 있습니다."),
    PIN_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "NOTICE_PIN_LIMIT_EXCEEDED", "공지는 3개까지 고정할 수 있습니다."),
    EVERY_REPLY_EXISTS(
            HttpStatus.CONFLICT, "NOTICE_EVERY_REPLY_EXISTS", "'모든 답글에' 넣는 공지는 1개만 설정할 수 있습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
