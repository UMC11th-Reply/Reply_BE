package com.umc.reply.domain.notification.enums;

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
    FEEDBACK_ANSWER
}
