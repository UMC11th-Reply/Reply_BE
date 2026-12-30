package com.umc.reply.domain.auth.controller;

import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.AccessTokenProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 소셜 로그인 없이 토큰을 준다. 운영 서버에는 만들어지지 않는다. */
@Tag(name = "개발용")
@Profile("!prod & (local | dev)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/dev/token")
public class DevTokenController {

    private final AccessTokenProvider accessTokenProvider;

    @Operation(summary = "개발용 토큰 받기")
    @SecurityRequirements
    @PostMapping
    public ApiResponse<DevTokenResponse> create(@Valid @RequestBody DevTokenRequest request) {
        return ApiResponse.ok(new DevTokenResponse(accessTokenProvider.create(request.memberId())));
    }

    public record DevTokenRequest(@NotNull @Positive Long memberId) {}

    public record DevTokenResponse(String accessToken) {}
}
