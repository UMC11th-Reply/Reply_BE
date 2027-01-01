package com.umc.reply.domain.reply.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 리뷰가 있으면 상황이 있어야 하고, 리뷰가 없으면 리뷰에서 나온 값도 없어야 한다. */
@Constraint(validatedBy = MatchesReviewValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface MatchesReview {

    String message() default "리뷰가 없으면 보낼 수 없습니다.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
