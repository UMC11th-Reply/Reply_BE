package com.umc.reply.domain.admin.feedback.dto;

import com.umc.reply.global.validation.StorableText;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.CodePointLength;

public record FeedbackAnswerRequest(
        @NotBlank @StorableText @CodePointLength(max = 2000) String answer) {
    public FeedbackAnswerRequest {
        answer = answer == null ? null : answer.strip();
    }
}
