package com.umc.reply.domain.admin.feedback.dto;

import java.time.Instant;
import java.util.List;

public record AdminFeedbackDetailResponse(
        AdminFeedbackSummaryResponse summary,
        String content,
        String reproduction,
        String reason,
        String appVersion,
        String device,
        String answer,
        Instant answeredAt,
        List<Short> imagePositions) {}
