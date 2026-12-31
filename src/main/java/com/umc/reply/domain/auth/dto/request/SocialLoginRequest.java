package com.umc.reply.domain.auth.dto.request;

import com.umc.reply.domain.auth.enums.SocialProvider;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SocialLoginRequest(
        @Schema(description = "로그인 수단", example = "KAKAO") @NotNull(message = "로그인 수단을 보내 주세요.")
                SocialProvider provider,
        @Schema(description = "Apple·카카오가 준 로그인 증명", example = "id_token_example")
                @NotBlank(message = "로그인 증명을 보내 주세요.")
                @Size(max = 5000, message = "로그인 증명이 너무 깁니다.")
                String idToken,
        @Schema(description = "Apple이 준 일회용 코드. 카카오는 null", example = "null", nullable = true)
                @Size(max = 1000, message = "일회용 코드가 너무 깁니다.")
                String authorizationCode,
        @Schema(description = "로그인할 때마다 앱이 새로 만든 값의 원문", example = "n-0S6_WzA2Mj")
                @NotBlank(message = "nonce를 보내 주세요.")
                @Size(max = 200, message = "nonce가 너무 깁니다.")
                String nonce) {

    /** 로그인 증명이 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "SocialLoginRequest[provider=" + provider + "]";
    }
}
