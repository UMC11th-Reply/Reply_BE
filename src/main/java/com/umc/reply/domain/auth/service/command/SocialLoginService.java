package com.umc.reply.domain.auth.service.command;

import com.umc.reply.domain.auth.dto.request.SocialLoginRequest;
import com.umc.reply.domain.auth.dto.response.SocialLoginResponse;
import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.external.social.SocialTokenVerifier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Apple·카카오 서버를 부르는 확인은 DB 트랜잭션 밖에서 끝내고 가입으로 넘어간다. */
@Service
@RequiredArgsConstructor
public class SocialLoginService {

    private final SocialTokenVerifier socialTokenVerifier;
    private final SignUpCommandService signUpCommandService;

    public SocialLoginResponse login(SocialLoginRequest request) {
        // 연결을 끊을 때 쓰는 토큰으로 바꾸는 작업은 Apple 키가 준비되면 회원 탈퇴와 함께 붙인다.
        if (request.provider() == SocialProvider.APPLE
                && !StringUtils.hasText(request.authorizationCode())) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String providerUserId =
                socialTokenVerifier.verify(request.provider(), request.idToken(), request.nonce());
        return signUpCommandService.loginOrSignUp(request.provider(), providerUserId);
    }
}
