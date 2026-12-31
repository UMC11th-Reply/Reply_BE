package com.umc.reply.domain.notification.port;

import com.umc.reply.domain.notification.enums.NotificationType;

/**
 * 회원이 켜 둔 알림. 끈 알림은 푸시로 보내지 않고 앱의 알림 목록에만 남긴다.
 *
 * @param all 전체 알림. 끄면 나머지와 관계없이 보내지 않는다
 * @param credit 답글 횟수
 * @param service 서비스 공지
 * @param report 월별 리포트
 */
public record PushSetting(boolean all, boolean credit, boolean service, boolean report) {

    /** 가게 공지 기간 종료와 문의 답변은 따로 끄는 설정이 없어 전체 알림만 따른다. */
    public boolean allows(NotificationType type) {
        return all
                && switch (type) {
                    case AD_REWARD, MONTHLY_REFILL, CREDIT_LOW, CREDIT_EXHAUSTED -> credit;
                    case SERVICE_NOTICE -> service;
                    case MONTHLY_REPORT -> report;
                    case NOTICE_EXPIRED, FEEDBACK_ANSWER -> true;
                };
    }
}
