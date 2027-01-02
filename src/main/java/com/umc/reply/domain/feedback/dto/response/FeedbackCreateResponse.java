package com.umc.reply.domain.feedback.dto.response;

import com.umc.reply.domain.feedback.entity.Feedback;
import com.umc.reply.domain.feedback.enums.FeedbackStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public record FeedbackCreateResponse(
        @Schema(description = "문의 번호", example = "42") long id,
        @Schema(description = "처리 상태", example = "RECEIVED") FeedbackStatus status,
        @Schema(description = "접수 시각", example = "2026-12-28T14:06:00+09:00")
                OffsetDateTime createdAt) {

    public static FeedbackCreateResponse of(Feedback feedback, ZoneId zone) {
        return new FeedbackCreateResponse(
                feedback.getId(),
                feedback.getStatus(),
                feedback.getCreatedAt().atZone(zone).toOffsetDateTime());
    }
}
