package com.umc.reply.domain.reply.dto.response;

import com.umc.reply.domain.reply.entity.Reply;
import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.domain.reply.enums.ReviewSituation;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Set;

/** 리포트가 세는 리뷰 1건. 같은 리뷰로 저장한 답글이 여러 개면 마지막 답글의 값이다. */
public record MonthlyReviewResponse(
        long replyId,
        String review,
        Short rating,
        ReviewSituation situation,
        Set<ReviewCause> causes,
        OffsetDateTime createdAt) {

    /** 답글 목록과 같게 초 단위로 보낸다. */
    public static MonthlyReviewResponse of(Reply reply, ZoneId zone) {
        return new MonthlyReviewResponse(
                reply.getId(),
                reply.getReview(),
                reply.getRating(),
                reply.getSituation(),
                Set.copyOf(reply.getCauses()),
                reply.getCreatedAt()
                        .atZone(zone)
                        .toOffsetDateTime()
                        .truncatedTo(ChronoUnit.SECONDS));
    }

    /** 리뷰가 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "MonthlyReviewResponse[replyId=" + replyId + "]";
    }
}
