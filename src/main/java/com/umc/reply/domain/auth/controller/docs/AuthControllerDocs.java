package com.umc.reply.domain.auth.controller.docs;

import com.umc.reply.domain.auth.dto.request.LogoutRequest;
import com.umc.reply.domain.auth.dto.request.RefreshTokenRequest;
import com.umc.reply.domain.auth.dto.request.SocialLoginRequest;
import com.umc.reply.domain.auth.dto.response.SocialLoginResponse;
import com.umc.reply.domain.auth.dto.response.TokenResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "로그인")
public interface AuthControllerDocs {

    @Operation(
            summary = "[A105] 소셜 로그인·가입",
            description =
                    """
                    처음 온 소셜 계정이면 회원과 빈 가게를 만듭니다.
                    nonce는 원문을 보냅니다. Apple SDK에는 nonce의 SHA-256 값(소문자 16진수)을, 카카오 SDK에는 원문을 넣습니다.
                    Apple은 authorizationCode도 필요합니다.
                    """)
    @SecurityRequirements
    ApiResponse<SocialLoginResponse> socialLogin(@Valid SocialLoginRequest request);

    @Operation(
            summary = "[A105] 토큰 재발급",
            description =
                    """
                    두 토큰을 모두 새로 줍니다. 이전 재발급 토큰은 바로 쓸 수 없습니다.
                    같은 토큰이 두 번 오면 먼저 온 요청만 성공합니다.
                    """)
    @SecurityRequirements
    ApiResponse<TokenResponse> reissue(@Valid RefreshTokenRequest request);

    @Operation(
            summary = "[G103] 로그아웃",
            description = "이 기기의 재발급 토큰과 푸시 기기 토큰을 지웁니다. 이미 로그아웃한 토큰이어도 200입니다.")
    ApiResponse<Void> logout(long memberId, @Valid LogoutRequest request);
}
