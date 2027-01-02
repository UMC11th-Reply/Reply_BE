package com.umc.reply.domain.report.service.command;

import com.umc.reply.domain.report.exception.ReportErrorCode;
import com.umc.reply.domain.report.repository.MonthlyReportRepository;
import com.umc.reply.domain.store.service.query.StoreIdQueryService;
import com.umc.reply.global.exception.BusinessException;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ReportCommandService {

    private final StoreIdQueryService storeIdQueryService;
    private final MonthlyReportRepository monthlyReportRepository;
    private final Clock clock;

    /** 다른 가게의 리포트도 없는 리포트로 답한다. */
    public void read(long memberId, String yearMonth) {
        long storeId = storeIdQueryService.getMyStoreId(memberId);
        if (monthlyReportRepository.markRead(storeId, yearMonth, clock.instant()) == 0) {
            throw new BusinessException(ReportErrorCode.NOT_FOUND);
        }
    }

    /** 답글이 지워진 달과 다음 달의 리포트를 다시 만들게 한다. 다음 달 리포트는 지난달과 비교하기 때문이다. */
    public void requestRefresh(long storeId, Collection<YearMonth> changedMonths) {
        List<String> yearMonths =
                changedMonths.stream()
                        .flatMap(month -> Stream.of(month, month.plusMonths(1)))
                        .distinct()
                        .map(YearMonth::toString)
                        .toList();
        if (!yearMonths.isEmpty()) {
            monthlyReportRepository.requestRefresh(storeId, yearMonths);
        }
    }
}
