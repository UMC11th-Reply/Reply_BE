package com.umc.reply.domain.admin.feedback.dto;

import com.umc.reply.domain.feedback.entity.Feedback;
import com.umc.reply.domain.feedback.enums.FeedbackStatus;
import com.umc.reply.domain.feedback.enums.FeedbackType;
import java.time.Instant;

public record AdminFeedbackSummaryResponse(
        long id,
        long memberId,
        FeedbackType type,
        String title,
        FeedbackStatus status,
        Instant createdAt) {

    public static AdminFeedbackSummaryResponse from(Feedback feedback) {
        return new AdminFeedbackSummaryResponse(
                feedback.getId(),
                feedback.getMemberId(),
                feedback.getType(),
                feedback.getTitle(),
                feedback.getStatus(),
                feedback.getCreatedAt());
    }
}
