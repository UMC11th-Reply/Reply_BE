package com.umc.reply.domain.generation.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum GenerationErrorCode implements ErrorCode {
    NOT_FOUND(HttpStatus.NOT_FOUND, "GENERATION_NOT_FOUND", "답글 생성 기록을 찾을 수 없습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
