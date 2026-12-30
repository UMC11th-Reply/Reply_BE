package com.umc.reply.domain.usage.service.query;

import com.umc.reply.domain.usage.dto.response.UsageResponse;
import com.umc.reply.domain.usage.entity.MonthlyUsage;
import com.umc.reply.domain.usage.repository.MonthlyUsageRepository;
import com.umc.reply.domain.usage.repository.UsageHistoryRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UsageQueryService {

    private final MonthlyUsageRepository monthlyUsageRepository;
    private final UsageHistoryRepository usageHistoryRepository;
    private final Clock clock;

    /** 이번 달 첫 조회면 기본 횟수로 한 줄을 만들기 때문에 읽기 전용이 아니다. */
    @Transactional
    public UsageResponse getMyUsage(long memberId) {
        String yearMonth = YearMonth.now(clock).toString();
        MonthlyUsage usage =
                monthlyUsageRepository
                        .findByMemberIdAndYearMonth(memberId, yearMonth)
                        .or(() -> create(memberId, yearMonth))
                        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
        return UsageResponse.of(usage, usageHistoryRepository.countByDate(usage.getId()));
    }

    private Optional<MonthlyUsage> create(long memberId, String yearMonth) {
        monthlyUsageRepository.insertIfAbsent(memberId, yearMonth);
        return monthlyUsageRepository.findByMemberIdAndYearMonth(memberId, yearMonth);
    }
}
