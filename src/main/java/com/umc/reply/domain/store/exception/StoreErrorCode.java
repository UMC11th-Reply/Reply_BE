package com.umc.reply.domain.store.exception;

import com.umc.reply.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum StoreErrorCode implements ErrorCode {
    MENU_DUPLICATED(HttpStatus.CONFLICT, "STORE_MENU_DUPLICATED", "이미 등록한 메뉴입니다."),
    MENU_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "STORE_MENU_LIMIT_EXCEEDED", "메뉴는 50개까지 등록할 수 있습니다."),
    BANNED_WORD_DUPLICATED(HttpStatus.CONFLICT, "STORE_BANNED_WORD_DUPLICATED", "이미 등록한 금지어입니다."),
    BANNED_WORD_LIMIT_EXCEEDED(
            HttpStatus.CONFLICT, "STORE_BANNED_WORD_LIMIT_EXCEEDED", "금지어는 50개까지 등록할 수 있습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
