package com.umc.reply.domain.auth.service.query;

import com.umc.reply.domain.auth.entity.SocialAccount;
import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.domain.auth.repository.SocialAccountRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SocialAccountQueryService {

    private final SocialAccountRepository socialAccountRepository;

    /** 같은 소셜 계정의 로그인·탈퇴와 겹치지 않게 잠그고 찾는다. 이미 탈퇴했으면 비어 있다. */
    @Transactional
    public Optional<SocialAccount> findWithLock(long memberId) {
        return socialAccountRepository
                .findByMemberId(memberId)
                .flatMap(account -> {
                    socialAccountRepository.lock(
                            account.getProvider() + ":" + account.getProviderUserId());
                    return socialAccountRepository.findByMemberId(memberId);
                });
    }

    /** 가입한 방식. 탈퇴한 회원이면 비어 있다. */
    public Optional<SocialProvider> findProvider(long memberId) {
        return socialAccountRepository.findByMemberId(memberId).map(SocialAccount::getProvider);
    }
}
