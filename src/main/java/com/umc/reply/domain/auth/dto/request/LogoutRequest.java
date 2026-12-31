package com.umc.reply.domain.auth.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LogoutRequest(
        @Schema(description = "이 기기에서 마지막으로 받은 재발급 토큰", example = "r_example")
                @NotBlank(message = "재발급 토큰을 보내 주세요.")
                @Size(max = 200, message = "재발급 토큰이 너무 깁니다.")
                String refreshToken,
        @Schema(
                        description = "이 기기의 푸시 토큰. 알림을 허용하지 않아 없으면 null",
                        example = "device_token_example",
                        nullable = true)
                @Pattern(regexp = "[!-~]{1,2000}", message = "기기 토큰의 형식을 확인해 주세요.")
                String deviceToken) {

    /** 토큰이 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "LogoutRequest[]";
    }
}
