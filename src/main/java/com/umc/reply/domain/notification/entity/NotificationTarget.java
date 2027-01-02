package com.umc.reply.domain.notification.entity;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;

/** 알림을 눌렀을 때 화면 이동에 필요한 값. 종류에 맞는 값 하나만 담고 나머지는 저장하지 않는다. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NotificationTarget(
        @Schema(description = "MONTHLY_REPORT일 때 리포트의 달", example = "2026-12") String yearMonth,
        @Schema(description = "NOTICE_EXPIRED일 때 공지 번호", example = "12") Long noticeId,
        @Schema(description = "FEEDBACK_ANSWER일 때 문의 번호", example = "41") Long feedbackId) {

    public static NotificationTarget report(YearMonth yearMonth) {
        return new NotificationTarget(yearMonth.toString(), null, null);
    }

    public static NotificationTarget notice(long noticeId) {
        return new NotificationTarget(null, noticeId, null);
    }

    public static NotificationTarget feedback(long feedbackId) {
        return new NotificationTarget(null, null, feedbackId);
    }
}
