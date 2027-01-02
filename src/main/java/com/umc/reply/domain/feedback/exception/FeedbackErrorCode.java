package com.umc.reply.domain.feedback.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum FeedbackErrorCode implements ErrorCode {
    NOT_FOUND(HttpStatus.NOT_FOUND, "FEEDBACK_NOT_FOUND", "문의를 찾을 수 없습니다."),
    IMAGE_INVALID(HttpStatus.BAD_REQUEST, "FEEDBACK_IMAGE_INVALID", "첨부할 수 없는 사진입니다."),
    ALREADY_ANSWERED(HttpStatus.CONFLICT, "FEEDBACK_ALREADY_ANSWERED", "이미 처리된 문의입니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
