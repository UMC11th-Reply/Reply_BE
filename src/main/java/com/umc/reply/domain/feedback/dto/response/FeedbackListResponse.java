package com.umc.reply.domain.feedback.dto.response;

import com.umc.reply.domain.feedback.entity.Feedback;
import com.umc.reply.domain.feedback.enums.FeedbackReason;
import com.umc.reply.domain.feedback.enums.FeedbackStatus;
import com.umc.reply.domain.feedback.enums.FeedbackType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

public record FeedbackListResponse(
        @Schema(description = "내 문의 총건수", example = "2") long totalCount,
        @Schema(description = "최신순. 없으면 빈 목록") List<Item> items,
        @Schema(description = "다음 페이지를 부를 때 그대로 보낼 값. 마지막 페이지면 null", nullable = true)
                String nextCursor) {

    @Schema(name = "FeedbackListItem")
    public record Item(
            @Schema(description = "문의 번호", example = "42") long id,
            FeedbackType type,
            FeedbackStatus status,
            @Schema(description = "제목. AWKWARD는 없을 수 있음", example = "설정 화면 오류", nullable = true)
                    String title,
            @Schema(description = "어색한 이유. AWKWARD만 있음", nullable = true) FeedbackReason reason,
            @Schema(description = "접수 시각", example = "2026-12-28T14:06:00+09:00")
                    OffsetDateTime createdAt) {

        public static Item of(Feedback feedback, ZoneId zone) {
            return new Item(
                    feedback.getId(),
                    feedback.getType(),
                    feedback.getStatus(),
                    feedback.getTitle(),
                    feedback.getReason(),
                    feedback.getCreatedAt().atZone(zone).toOffsetDateTime());
        }
    }
}
