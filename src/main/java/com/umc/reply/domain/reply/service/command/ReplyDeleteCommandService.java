package com.umc.reply.domain.reply.service.command;

import com.umc.reply.domain.reply.dto.response.ReplyDeleteAllResponse;
import com.umc.reply.domain.reply.exception.ReplyErrorCode;
import com.umc.reply.domain.reply.repository.ReplyRepository;
import com.umc.reply.domain.reply.service.ReplyPeriod;
import com.umc.reply.domain.report.service.command.ReportCommandService;
import com.umc.reply.domain.store.service.query.StoreIdQueryService;
import com.umc.reply.global.exception.BusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 답글을 지우고 관련 리포트를 다시 만들게 한다. 이미 쓴 횟수는 돌려주지 않는다. */
@Service
@RequiredArgsConstructor
@Transactional
public class ReplyDeleteCommandService {

    private final StoreIdQueryService storeIdQueryService;
    private final ReportCommandService reportCommandService;
    private final ReplyRepository replyRepository;
    private final Clock clock;

    /** 이미 지웠거나 다른 가게의 답글이면 없는 답글로 답한다. */
    public void delete(long memberId, long replyId) {
        long storeId = storeIdQueryService.getMyStoreId(memberId);
        Instant createdAt =
                replyRepository
                        .deleteByIdAndStoreId(replyId, storeId)
                        .orElseThrow(() -> new BusinessException(ReplyErrorCode.NOT_FOUND));
        refreshReports(storeId, List.of(createdAt));
    }

    /** 기간을 보내지 않으면 모든 답글을 지운다. */
    public ReplyDeleteAllResponse deleteAll(long memberId, String startDate, String endDate) {
        ReplyPeriod period = ReplyPeriod.ofDates(startDate, endDate, clock);
        long storeId = storeIdQueryService.getMyStoreId(memberId);
        List<Instant> createdAts =
                replyRepository.deleteAllByPeriod(storeId, period.from(), period.to());
        refreshReports(storeId, createdAts);
        return new ReplyDeleteAllResponse(createdAts.size());
    }

    private void refreshReports(long storeId, List<Instant> createdAts) {
        Set<YearMonth> months =
                createdAts.stream()
                        .map(createdAt -> YearMonth.from(createdAt.atZone(clock.getZone())))
                        .collect(Collectors.toSet());
        reportCommandService.requestRefresh(storeId, months);
    }
}
