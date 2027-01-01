package com.umc.reply.domain.reply.validation;

import com.umc.reply.domain.reply.dto.request.ReplySaveRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class MatchesReviewValidator
        implements ConstraintValidator<MatchesReview, ReplySaveRequest> {

    /** 어느 칸이 틀렸는지 응답하도록 오류를 칸마다 남긴다. */
    @Override
    public boolean isValid(ReplySaveRequest request, ConstraintValidatorContext context) {
        context.disableDefaultConstraintViolation();
        if (request.review() != null) {
            return check(request.situation() != null, "situation", "상황을 보내 주세요.", context);
        }
        String message = context.getDefaultConstraintMessageTemplate();
        boolean noCauses = request.causes() == null || request.causes().isEmpty();
        return check(request.rating() == null, "rating", message, context)
                & check(request.situation() == null, "situation", message, context)
                & check(noCauses, "causes", message, context)
                & check(!Boolean.TRUE.equals(request.urgent()), "urgent", message, context);
    }

    private boolean check(
            boolean valid, String field, String message, ConstraintValidatorContext context) {
        if (!valid) {
            context.buildConstraintViolationWithTemplate(message)
                    .addPropertyNode(field)
                    .addConstraintViolation();
        }
        return valid;
    }
}
