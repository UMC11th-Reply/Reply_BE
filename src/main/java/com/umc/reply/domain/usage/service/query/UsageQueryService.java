package com.umc.reply.domain.usage.service.query;

import com.umc.reply.domain.usage.dto.response.UsageResponse;
import com.umc.reply.domain.usage.repository.MonthlyUsageRepository;
import com.umc.reply.domain.usage.repository.UsageByDate;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UsageQueryService {

    private final MonthlyUsageRepository monthlyUsageRepository;
    private final Clock clock;

    /** 이번 달 첫 조회면 기본 횟수로 한 줄을 만들기 때문에 읽기 전용이 아니다. */
    @Transactional
    public UsageResponse getMyUsage(long memberId) {
        YearMonth month = YearMonth.now(clock);
        List<UsageByDate> usage = monthlyUsageRepository.findByDate(memberId, month.toString());
        if (usage.isEmpty()) {
            monthlyUsageRepository.insertIfAbsent(memberId, month.toString());
            usage = monthlyUsageRepository.findByDate(memberId, month.toString());
        }
        if (usage.isEmpty()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return UsageResponse.of(month, usage);
    }
}
