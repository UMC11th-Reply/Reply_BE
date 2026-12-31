package com.umc.reply.domain.reply.service.query;

import com.umc.reply.domain.reply.dto.response.MonthlyReviewResponse;
import com.umc.reply.domain.reply.entity.Reply;
import com.umc.reply.domain.reply.repository.ReplyRepository;
import com.umc.reply.domain.reply.service.ReplyPeriod;
import java.time.Clock;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MonthlyReviewQueryService {

    private final ReplyRepository replyRepository;
    private final Clock clock;

    /**
     * 한국 시간으로 그 달에 답글을 저장한 리뷰를 최신순으로 돌려준다.
     *
     * <p>저장된 글자가 같으면 같은 리뷰로 보고 마지막 답글만 남긴다. 리뷰 없이 다듬은 답글은 뺀다.
     */
    public List<MonthlyReviewResponse> getReviews(long storeId, YearMonth month) {
        ReplyPeriod period = ReplyPeriod.ofMonth(month, clock.getZone());
        Map<String, Reply> latestReplies = new LinkedHashMap<>();
        replyRepository
                .findReviewed(storeId, period.from(), period.to())
                .forEach(reply -> latestReplies.putIfAbsent(reply.getReview(), reply));
        return latestReplies.values().stream()
                .map(reply -> MonthlyReviewResponse.of(reply, clock.getZone()))
                .toList();
    }
}
