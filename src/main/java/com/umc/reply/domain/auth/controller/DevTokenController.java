package com.umc.reply.domain.auth.controller;

import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.AccessTokenProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 소셜 로그인 없이 토큰을 준다. 운영 서버에는 만들어지지 않는다. */
@Tag(name = "개발용")
@Profile("!prod & (local | dev)")
@RestController
@RequestMapping("/api/v1/dev/token")
public class DevTokenController {

    private final AccessTokenProvider accessTokenProvider;
    private final String password;

    /** local에는 비밀번호 설정이 없어 null이다. dev에서 값을 빠뜨리면 빈 문자열이고, 모든 요청을 거절한다. */
    public DevTokenController(
            AccessTokenProvider accessTokenProvider,
            @Value("${reply.dev-token.password:#{null}}") String password) {
        this.accessTokenProvider = accessTokenProvider;
        this.password = password;
    }

    @Operation(summary = "개발용 토큰 받기", description = "개발 서버에서는 팀 비밀번호(password)도 보냅니다. 로컬에서는 생략합니다.")
    @SecurityRequirements
    @PostMapping
    public ApiResponse<DevTokenResponse> create(@Valid @RequestBody DevTokenRequest request) {
        if (password != null && !matches(request.password())) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        return ApiResponse.ok(new DevTokenResponse(accessTokenProvider.create(request.memberId())));
    }

    private boolean matches(String input) {
        return input != null
                && !password.isBlank()
                && MessageDigest.isEqual(
                        password.getBytes(StandardCharsets.UTF_8),
                        input.getBytes(StandardCharsets.UTF_8));
    }

    public record DevTokenRequest(@NotNull @Positive Long memberId, String password) {}

    public record DevTokenResponse(String accessToken) {}
}
