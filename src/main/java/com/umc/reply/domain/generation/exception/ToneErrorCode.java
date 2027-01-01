package com.umc.reply.domain.generation.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ToneErrorCode implements ErrorCode {
    PERSONAL_UNAVAILABLE(HttpStatus.CONFLICT, "TONE_PERSONAL_UNAVAILABLE", "내 말투에 사용할 답글이 없습니다."),
    SAMPLE_NOT_FOUND(HttpStatus.NOT_FOUND, "TONE_SAMPLE_NOT_FOUND", "말투 예시를 찾을 수 없습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
