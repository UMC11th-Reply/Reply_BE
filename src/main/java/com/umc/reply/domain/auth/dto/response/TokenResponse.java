package com.umc.reply.domain.auth.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record TokenResponse(
        @Schema(description = "API를 부를 때 쓰는 토큰. 1시간", example = "access_token_example")
                String accessToken,
        @Schema(description = "재발급할 때 쓰는 토큰. 30일", example = "r_example") String refreshToken) {

    /** 토큰이 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "TokenResponse[]";
    }
}
