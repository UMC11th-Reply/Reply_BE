package com.umc.reply.domain.generation.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ToneErrorCode implements ErrorCode {
    PERSONAL_UNAVAILABLE(HttpStatus.CONFLICT, "TONE_PERSONAL_UNAVAILABLE", "내 말투에 사용할 답글이 없습니다."),
    SAMPLE_NOT_FOUND(HttpStatus.NOT_FOUND, "TONE_SAMPLE_NOT_FOUND", "말투 예시를 찾을 수 없습니다."),
    SAMPLE_DUPLICATE(HttpStatus.CONFLICT, "TONE_SAMPLE_DUPLICATE", "이미 추가한 답글이에요."),
    SAMPLE_LIMIT_EXCEEDED(
            HttpStatus.CONFLICT,
            "TONE_SAMPLE_LIMIT_EXCEEDED",
            "최대 20개까지 추가할 수 있어요. 안 쓰는 답글을 지우고 추가해 주세요");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
