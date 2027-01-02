package com.umc.reply.domain.auth.service.command;

import com.umc.reply.domain.auth.dto.response.TokenResponse;
import com.umc.reply.domain.auth.entity.RefreshToken;
import com.umc.reply.domain.auth.exception.AuthErrorCode;
import com.umc.reply.domain.auth.repository.RefreshTokenRepository;
import com.umc.reply.domain.notification.service.command.DeviceTokenCommandService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.security.AccessTokenProvider;
import com.umc.reply.global.security.Sha256;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class TokenCommandService {

    private static final Duration REFRESH_VALIDITY = Duration.ofDays(30);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final AccessTokenProvider accessTokenProvider;
    private final DeviceTokenCommandService deviceTokenCommandService;
    private final Clock clock;

    public TokenResponse issue(long memberId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String refreshToken = "r_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokenRepository.save(
                new RefreshToken(
                        memberId,
                        Sha256.hex(refreshToken),
                        clock.instant().plus(REFRESH_VALIDITY)));
        return new TokenResponse(accessTokenProvider.create(memberId), refreshToken);
    }

    /** 쓴 토큰은 지우고 새로 준다. 재발급할 때마다 유효 기간이 다시 30일이 된다. */
    public TokenResponse reissue(String refreshToken) {
        String tokenHash = Sha256.hex(refreshToken);
        refreshTokenRepository.lockMember(tokenHash);
        return refreshTokenRepository
                .use(tokenHash, clock.instant())
                .map(this::issue)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID));
    }

    /** 로그아웃한 기기로 푸시가 가지 않게 기기 토큰도 함께 지운다. */
    public void logout(long memberId, String refreshToken, String deviceToken) {
        refreshTokenRepository.deleteByMemberIdAndTokenHash(memberId, Sha256.hex(refreshToken));
        deviceTokenCommandService.delete(memberId, deviceToken);
    }
}
