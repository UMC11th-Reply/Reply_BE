package com.umc.reply.domain.store.service.command;

import com.umc.reply.domain.notification.entity.NotificationTarget;
import com.umc.reply.domain.notification.enums.NotificationType;
import com.umc.reply.domain.notification.service.command.NotificationCommandService;
import com.umc.reply.domain.store.repository.ExpiredNotice;
import com.umc.reply.domain.store.repository.StoreNoticeRepository;
import java.time.Clock;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 어제 끝난 공지를 알린다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class NoticeExpiryNotifier {

    private final StoreNoticeRepository storeNoticeRepository;
    private final NotificationCommandService notificationCommandService;
    private final Clock clock;

    /** 한 시간마다 실행한다. 0시에 서버가 꺼져 있었으면 다음 실행 때 알리고, 이미 알린 공지는 건너뛴다. */
    @Scheduled(cron = "0 1 * * * *")
    public void notifyExpired() {
        LocalDate endDate = LocalDate.now(clock).minusDays(1);
        for (ExpiredNotice notice : storeNoticeRepository.findExpired(endDate)) {
            save(notice, endDate);
        }
    }

    private void save(ExpiredNotice notice, LocalDate endDate) {
        long noticeId = notice.getNoticeId();
        try {
            notificationCommandService.createNotification(
                    notice.getMemberId(),
                    NotificationType.NOTICE_EXPIRED,
                    NotificationType.NOTICE_EXPIRED + ":" + noticeId + ":" + endDate,
                    "공지 기간이 끝났어요",
                    "‘" + notice.getContent() + "’ 공지를 답글에서 뺐어요",
                    NotificationTarget.notice(noticeId));
        } catch (RuntimeException e) {
            // 예외 메시지에 공지 내용이 섞일 수 있어 종류만 남긴다.
            log.warn(
                    "공지 종료 알림을 저장하지 못했습니다. noticeId={}, exception={}",
                    noticeId,
                    e.getClass().getName());
        }
    }
}
