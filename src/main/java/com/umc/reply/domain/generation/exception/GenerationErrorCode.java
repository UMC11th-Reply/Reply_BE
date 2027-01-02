package com.umc.reply.domain.generation.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum GenerationErrorCode implements ErrorCode {
    NOT_REVIEW(HttpStatus.UNPROCESSABLE_CONTENT, "GENERATION_NOT_REVIEW", "고객 리뷰를 입력해 주세요."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "GENERATION_NOT_FOUND", "답글 생성 기록을 찾을 수 없습니다."),
    MISMATCH(HttpStatus.CONFLICT, "GENERATION_INPUT_MISMATCH", "처음 요청과 글이 다릅니다."),
    IN_PROGRESS(HttpStatus.CONFLICT, "GENERATION_IN_PROGRESS", "이미 처리 중인 요청입니다."),
    DUPLICATE(HttpStatus.CONFLICT, "COMMON_DUPLICATE_REQUEST", "다른 요청에 사용한 키입니다."),
    UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "GENERATION_UNAVAILABLE", "답글 생성 설정을 확인해 주세요."),
    FAILED(HttpStatus.BAD_GATEWAY, "GENERATION_FAILED", "답글을 만들지 못했습니다."),
    TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "GENERATION_TIMEOUT", "답글 생성 시간이 초과되었습니다.");
    private final HttpStatus status;
    private final String code;
    private final String message;
}
