package com.umc.reply.domain.member.service.query;

import com.umc.reply.domain.member.entity.Terms;
import com.umc.reply.domain.member.repository.TermsRepository;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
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

    /** 종류마다 지금 시행 중인 약관을 한 개씩, 약관 창에 보이는 순서로 준다. */
    public List<Terms> findActive() {
        return termsRepository.findActive(clock.instant()).stream()
                .sorted(Comparator.comparing(Terms::getType))
                .toList();
    }
}
