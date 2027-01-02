package com.umc.reply.domain.member.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum MemberErrorCode implements ErrorCode {
    PROFILE_IMAGE_INVALID(
            HttpStatus.BAD_REQUEST,
            "MEMBER_PROFILE_IMAGE_INVALID",
            "10MB 이하의 JPG, PNG, HEIC 사진을 올려 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
