package com.umc.reply.domain.auth.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record SocialLoginResponse(
        @Schema(description = "API를 부를 때 쓰는 토큰. 1시간", example = "access_token_example")
                String accessToken,
        @Schema(description = "재발급할 때 쓰는 토큰. 30일", example = "r_example") String refreshToken,
        @Schema(description = "이번 요청으로 처음 가입했는지", example = "true") boolean isNewMember,
        @Schema(description = "필수 약관에 모두 동의했는지. false면 약관 화면을 띄웁니다", example = "false")
                boolean requiredTermsAgreed) {

    /** 토큰이 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "SocialLoginResponse[]";
    }
}
