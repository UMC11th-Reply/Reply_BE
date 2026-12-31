package com.umc.reply.domain.member.service.query;

import com.umc.reply.domain.member.repository.TermsRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TermsQueryService {

    private final TermsRepository termsRepository;
    private final Clock clock;

    public boolean hasAgreedToRequired(long memberId) {
        return termsRepository.hasAgreedToRequired(memberId, clock.instant());
    }
}
