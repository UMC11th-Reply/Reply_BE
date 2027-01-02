package com.umc.reply.domain.reply.dto.response;

import com.umc.reply.domain.reply.entity.Reply;
import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.domain.reply.enums.ReviewSituation;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

public record ReplyResponse(
        @Schema(description = "답글 기록 번호", example = "15") long id,
        @Schema(
                        description = "개인정보를 지운 리뷰. 리뷰 없이 다듬었으면 null",
                        example = "라떼가 고소했어요.",
                        nullable = true)
                String review,
        @Schema(description = "답글창에 넣은 답글", example = "라떼의 고소한 맛을 좋아해 주셔서 감사합니다!") String content,
        @Schema(description = "별점 1~5. 고르지 않았으면 null", example = "5", nullable = true) Short rating,
        @Schema(description = "상황. 리뷰 없이 다듬었으면 null", example = "PRAISE", nullable = true)
                ReviewSituation situation,
        @Schema(description = "원인. 2개까지, 없으면 빈 목록", example = "[\"TASTE\"]")
                List<ReviewCause> causes,
        @Schema(description = "긴급 리뷰 여부", example = "false") boolean urgent,
        @Schema(description = "저장한 시각", example = "2026-12-28T14:00:00+09:00")
                OffsetDateTime createdAt) {

    /** 저장할 때 돌려준 시각과 같게 초 단위로 보낸다. */
    public static ReplyResponse of(Reply reply, ZoneId zone) {
        return new ReplyResponse(
                reply.getId(),
                reply.getReview(),
                reply.getContent(),
                reply.getRating(),
                reply.getSituation(),
                reply.getCauses().stream().sorted().toList(),
                reply.isUrgent(),
                reply.getCreatedAt()
                        .atZone(zone)
                        .toOffsetDateTime()
                        .truncatedTo(ChronoUnit.SECONDS));
    }

    /** 리뷰와 답글이 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "ReplyResponse[id=" + id + "]";
    }
}
