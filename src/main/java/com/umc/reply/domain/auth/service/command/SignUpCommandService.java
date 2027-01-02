package com.umc.reply.domain.auth.service.command;

import com.umc.reply.domain.auth.dto.response.SocialLoginResponse;
import com.umc.reply.domain.auth.dto.response.TokenResponse;
import com.umc.reply.domain.auth.entity.SocialAccount;
import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.domain.auth.repository.SocialAccountRepository;
import com.umc.reply.domain.member.service.command.MemberCommandService;
import com.umc.reply.domain.member.service.command.WithdrawnMemberCommandService;
import com.umc.reply.domain.member.service.query.TermsQueryService;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class SignUpCommandService {

    private final SocialAccountRepository socialAccountRepository;
    private final MemberCommandService memberCommandService;
    private final WithdrawnMemberCommandService withdrawnMemberCommandService;
    private final TermsQueryService termsQueryService;
    private final TokenCommandService tokenCommandService;

    /** 처음 온 소셜 계정이면 가입시킨다. 같은 계정이 동시에 와도 회원은 한 명만 만든다. */
    public SocialLoginResponse loginOrSignUp(SocialProvider provider, String providerUserId) {
        socialAccountRepository.lock(provider + ":" + providerUserId);
        Optional<SocialAccount> account =
                socialAccountRepository.findByProviderAndProviderUserId(provider, providerUserId);
        long memberId =
                account.map(SocialAccount::getMemberId)
                        .orElseGet(() -> signUp(provider, providerUserId));
        TokenResponse tokens = tokenCommandService.issue(memberId);
        return new SocialLoginResponse(
                tokens.accessToken(),
                tokens.refreshToken(),
                account.isEmpty(),
                termsQueryService.hasAgreedToRequired(memberId));
    }

    private long signUp(SocialProvider provider, String providerUserId) {
        long memberId = memberCommandService.create();
        socialAccountRepository.save(new SocialAccount(memberId, provider, providerUserId));
        withdrawnMemberCommandService.carryOver(memberId, provider, providerUserId);
        return memberId;
    }
}
