package com.umc.reply.global.exception;

import java.util.Map;
import lombok.Getter;

/** Service에서 확인한 입력값 오류. 어느 칸이 틀렸는지 함께 응답한다. */
@Getter
public class InvalidInputException extends BusinessException {

    private final transient Map<String, String> errors;

    public InvalidInputException(String field, String message) {
        super(CommonErrorCode.INVALID_INPUT);
        this.errors = Map.of(field, message);
    }
}
