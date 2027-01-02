package com.umc.reply.domain.member.service.query;

import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.domain.auth.service.query.SocialAccountQueryService;
import com.umc.reply.domain.member.dto.response.MyInfoResponse;
import com.umc.reply.domain.member.dto.response.NotificationSettingsResponse;
import com.umc.reply.domain.member.entity.Member;
import com.umc.reply.domain.member.repository.MemberRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.external.storage.StorageClient;
import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberQueryService {

    private static final Duration IMAGE_VALIDITY = Duration.ofHours(1);

    private final MemberRepository memberRepository;
    private final SocialAccountQueryService socialAccountQueryService;
    private final TermsQueryService termsQueryService;
    private final StorageClient storageClient;
    private final Clock clock;

    public MyInfoResponse getMyInfo(long memberId) {
        Member member = find(memberId);
        SocialProvider provider =
                socialAccountQueryService
                        .findProvider(memberId)
                        .orElseThrow(MemberQueryService::withdrawn);
        return new MyInfoResponse(
                memberId,
                provider,
                termsQueryService.hasAgreedToRequired(memberId),
                imageUrl(member.getProfileImageKey()),
                member.getCreatedAt().atZone(clock.getZone()).toOffsetDateTime());
    }

    public NotificationSettingsResponse getSettings(long memberId) {
        return NotificationSettingsResponse.from(find(memberId));
    }

    /** 회원을 읽지 않는 기능이 탈퇴한 회원의 토큰을 거를 때 부른다. */
    public void validateExists(long memberId) {
        find(memberId);
    }

    private String imageUrl(String imageKey) {
        return imageKey == null ? null : storageClient.presignDownload(imageKey, IMAGE_VALIDITY);
    }

    private Member find(long memberId) {
        return memberRepository.findById(memberId).orElseThrow(MemberQueryService::withdrawn);
    }

    /** 토큰은 맞는데 회원이 없으면 탈퇴한 회원의 토큰이다. */
    private static BusinessException withdrawn() {
        return new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
}
