package com.umc.reply.domain.auth.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshTokenRequest(
        @Schema(description = "이 기기에서 마지막으로 받은 재발급 토큰", example = "r_example")
                @NotBlank(message = "재발급 토큰을 보내 주세요.")
                @Size(max = 200, message = "재발급 토큰이 너무 깁니다.")
                String refreshToken) {

    /** 토큰이 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "RefreshTokenRequest[]";
    }
}
