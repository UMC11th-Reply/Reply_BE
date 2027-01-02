package com.umc.reply.domain.member.service.command;

import com.umc.reply.domain.auth.entity.SocialAccount;
import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.global.external.social.KakaoUnlinkClient;
import com.umc.reply.global.external.storage.StorageClient;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** DB에서 탈퇴를 끝낸 뒤 사진과 카카오 연결을 지운다. 외부 호출이 실패해도 탈퇴는 그대로 둔다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class WithdrawService {

    private final MemberCommandService memberCommandService;
    private final StorageClient storageClient;
    private final KakaoUnlinkClient kakaoUnlinkClient;

    public void withdraw(long memberId) {
        SocialAccount account = memberCommandService.withdraw(memberId);
        // ponytail: 탈퇴 직전에 받은 업로드 주소로 10분 안에 올린 사진은 남는다. 문제가 되면 저장소 수명 규칙을 쓴다.
        for (String folder : List.of("profile", "feedback")) {
            String prefix = folder + "/" + memberId + "/";
            try {
                storageClient.deleteAll(prefix);
            } catch (RuntimeException e) {
                log.error(
                        "탈퇴한 회원의 사진을 지우지 못함. 직접 지워야 합니다: prefix={}, type={}",
                        prefix,
                        e.getClass().getName());
            }
        }
        // Apple 연결 해제는 Apple 키가 준비되면 붙인다.
        if (account.getProvider() == SocialProvider.KAKAO) {
            try {
                kakaoUnlinkClient.unlink(account.getProviderUserId());
            } catch (RuntimeException e) {
                log.warn("카카오 연결을 끊지 못함: type={}", e.getClass().getName());
            }
        }
    }
}
