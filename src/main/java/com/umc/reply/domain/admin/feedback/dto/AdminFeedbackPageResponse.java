package com.umc.reply.domain.admin.feedback.dto;

import java.util.List;

public record AdminFeedbackPageResponse(
        List<AdminFeedbackSummaryResponse> items, boolean hasNext) {}
