package com.umc.reply.domain.notification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 토큰은 공백 없는 영문, 숫자, 기호로만 온다. 더 길면 DB의 중복 검사 인덱스에 들어가지 않는다. */
public record DeviceTokenRegisterRequest(
        @Schema(description = "앱이 FCM에서 받은 기기 토큰", example = "device_token_example")
                @NotNull(message = "기기 토큰을 보내 주세요.")
                @Pattern(regexp = "[!-~]{1,2000}", message = "기기 토큰의 형식을 확인해 주세요.")
                String token) {

    /** 토큰이 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "DeviceTokenRegisterRequest[]";
    }
}
