package com.umc.reply.domain.notification.enums;

import java.time.LocalTime;
import java.time.ZonedDateTime;

/** 알림 종류. 앱은 이 값으로 아이콘과 이동할 화면을 정한다. */
public enum NotificationType {
    /** 월별 리포트 도착 */
    MONTHLY_REPORT,
    /** 광고로 답글 횟수 충전 */
    AD_REWARD,
    /** 매월 1일 답글 횟수 충전 */
    MONTHLY_REFILL,
    /** 남은 답글 3회 이하 */
    CREDIT_LOW,
    /** 남은 답글 소진 */
    CREDIT_EXHAUSTED,
    /** 가게 공지 기간 종료 */
    NOTICE_EXPIRED,
    /** Reply 팀의 서비스 공지 */
    SERVICE_NOTICE,
    /** 문의 답변 */
    FEEDBACK_ANSWER;

    private static final LocalTime MORNING = LocalTime.of(9, 0);

    /** 푸시를 보낼 시각. 자정 무렵에 생기는 알림은 아침 9시까지 기다리고 나머지는 바로 보낸다. */
    public ZonedDateTime pushAt(ZonedDateTime occurredAt) {
        return switch (this) {
            case MONTHLY_REPORT, MONTHLY_REFILL, NOTICE_EXPIRED -> nextMorning(occurredAt);
            case AD_REWARD, CREDIT_LOW, CREDIT_EXHAUSTED, SERVICE_NOTICE, FEEDBACK_ANSWER ->
                    occurredAt;
        };
    }

    private static ZonedDateTime nextMorning(ZonedDateTime occurredAt) {
        ZonedDateTime morning = occurredAt.with(MORNING);
        return occurredAt.isAfter(morning) ? morning.plusDays(1) : morning;
    }
}
