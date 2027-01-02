package com.umc.reply.domain.notification.service.command;

import com.umc.reply.domain.notification.dto.response.DeviceTokenResponse;
import com.umc.reply.domain.notification.repository.DeviceTokenRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class DeviceTokenCommandService {

    private final DeviceTokenRepository deviceTokenRepository;
    private final Clock clock;

    /** 같은 토큰을 다시 등록하면 등록 시각만 바꾼다. 다른 회원의 토큰이었으면 이 회원의 것으로 바꾼다. */
    public DeviceTokenResponse register(long memberId, String token) {
        return deviceTokenRepository
                .register(memberId, token, clock.instant().truncatedTo(ChronoUnit.MICROS))
                .map(deviceToken -> DeviceTokenResponse.of(deviceToken, clock.getZone()))
                // 저장하지 못했으면 탈퇴한 회원의 토큰이다.
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }

    /**
     * 로그아웃할 때 부른다. 부르는 쪽의 트랜잭션에 참여한다.
     *
     * <p>이미 없는 토큰이면 아무 일도 하지 않는다. 같은 기기에 다른 회원이 로그인해 그 회원의 것이 된 토큰은 지우지 않는다.
     *
     * @param token 앱이 보낸 기기 토큰. 알림을 허용하지 않은 기기면 null
     */
    public void delete(long memberId, String token) {
        deviceTokenRepository.deleteByMemberIdAndToken(memberId, token);
    }

    /** 로그인이 만료돼 남은 로그인이 하나도 없는 회원의 기기를 모두 지운다. 부르는 쪽의 트랜잭션에 참여한다. */
    public void deleteAll(long memberId) {
        deviceTokenRepository.deleteAllByMemberId(memberId);
    }

    /** 앱을 지우는 등으로 더는 푸시를 받을 수 없는 기기를 지운다. */
    public void deleteUnregistered(Collection<String> tokens) {
        deviceTokenRepository.deleteAllByTokenIn(tokens);
    }
}
