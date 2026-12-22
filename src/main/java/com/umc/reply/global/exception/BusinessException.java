package com.umc.reply.global.exception;

import lombok.Getter;

/** 도메인 규칙 위반을 알리는 예외. 도메인별 ErrorCode를 담아 던진다. */
@Getter
public class BusinessException extends RuntimeException {

    private final transient ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, Throwable cause) {
        super(errorCode.getMessage(), cause);
        this.errorCode = errorCode;
    }
}
