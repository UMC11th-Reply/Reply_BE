package com.umc.reply.domain.member.service.command;

import com.umc.reply.domain.member.dto.request.TermsAgreementRequest.Agreement;
import com.umc.reply.domain.member.entity.Terms;
import com.umc.reply.domain.member.exception.TermsErrorCode;
import com.umc.reply.domain.member.repository.TermsRepository;
import com.umc.reply.domain.member.service.query.TermsQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class TermsCommandService {

    private final TermsRepository termsRepository;
    private final TermsQueryService termsQueryService;
    private final Clock clock;

    /** 지금 시행 중인 약관만 받고, 필수 약관에 모두 동의했을 때만 저장한다. */
    public void agree(long memberId, List<Agreement> agreements) {
        // 번호 순서로 저장해 동시에 온 요청이 서로 기다리지 않게 한다.
        Map<Long, Boolean> agreedById = new TreeMap<>();
        agreements.forEach(agreement -> agreedById.put(agreement.termsId(), agreement.agreed()));

        List<Terms> active = termsQueryService.findActive();
        if (!active.stream().map(Terms::getId).toList().containsAll(agreedById.keySet())) {
            throw new BusinessException(TermsErrorCode.TERMS_NOT_FOUND);
        }
        if (!active.stream()
                .filter(Terms::isRequired)
                .allMatch(terms -> agreedById.getOrDefault(terms.getId(), false))) {
            throw new BusinessException(TermsErrorCode.REQUIRED_TERMS_MISSING);
        }

        Instant now = clock.instant();
        agreedById.forEach((termsId, agreed) -> {
            if (termsRepository.saveAgreement(memberId, termsId, agreed, now) == 0) {
                // 저장하지 못했으면 탈퇴한 회원의 토큰이다.
                throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
            }
        });
    }
}
