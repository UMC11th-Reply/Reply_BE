package com.umc.reply.domain.auth.controller;

import com.umc.reply.domain.auth.controller.docs.AuthControllerDocs;
import com.umc.reply.domain.auth.dto.request.LogoutRequest;
import com.umc.reply.domain.auth.dto.request.RefreshTokenRequest;
import com.umc.reply.domain.auth.dto.request.SocialLoginRequest;
import com.umc.reply.domain.auth.dto.response.SocialLoginResponse;
import com.umc.reply.domain.auth.dto.response.TokenResponse;
import com.umc.reply.domain.auth.service.command.SocialLoginService;
import com.umc.reply.domain.auth.service.command.TokenCommandService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthController implements AuthControllerDocs {

    private final SocialLoginService socialLoginService;
    private final TokenCommandService tokenCommandService;

    @Override
    @PostMapping("/social-login")
    public ApiResponse<SocialLoginResponse> socialLogin(@RequestBody SocialLoginRequest request) {
        return ApiResponse.ok(socialLoginService.login(request));
    }

    @Override
    @PostMapping("/token/reissue")
    public ApiResponse<TokenResponse> reissue(@RequestBody RefreshTokenRequest request) {
        return ApiResponse.ok(tokenCommandService.reissue(request.refreshToken()));
    }

    @Override
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @LoginMemberId long memberId, @RequestBody LogoutRequest request) {
        tokenCommandService.logout(memberId, request.refreshToken(), request.deviceToken());
        return ApiResponse.ok();
    }
}
