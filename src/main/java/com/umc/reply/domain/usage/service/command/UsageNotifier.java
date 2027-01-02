package com.umc.reply.domain.usage.service.command;

import com.umc.reply.domain.notification.enums.NotificationType;
import com.umc.reply.domain.notification.service.command.NotificationCommandService;
import com.umc.reply.domain.usage.event.AdRewardedEvent;
import com.umc.reply.domain.usage.event.UsageConfirmedEvent;
import com.umc.reply.domain.usage.repository.MonthlyUsageRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 답글 횟수 알림을 저장한다.
 *
 * <p>횟수와 보상을 저장한 뒤 다른 스레드에서 처리하므로, 알림 저장이 실패해도 횟수와 보상은 그대로다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UsageNotifier {

    private static final int LOW_COUNT = 3;

    private final NotificationCommandService notificationCommandService;
    private final MonthlyUsageRepository monthlyUsageRepository;
    private final Clock clock;

    @Async("applicationTaskExecutor")
    @TransactionalEventListener
    public void onAdRewarded(AdRewardedEvent event) {
        save(
                event.memberId(),
                NotificationType.AD_REWARD,
                event.adRewardId(),
                "AI 답글 5회를 받았어요",
                "광고 보상이 들어왔어요. 지금 남은 답글은 %d회예요".formatted(event.remainingCount()));
    }

    /** 확정할 때마다 1씩 줄기 때문에 4회에서 3회가 되는 생성은 하나뿐이다. 광고로 충전했다가 다시 3회가 되면 또 알린다. */
    @Async("applicationTaskExecutor")
    @TransactionalEventListener
    public void onUsageConfirmed(UsageConfirmedEvent event) {
        if (event.remainingCount() == LOW_COUNT) {
            save(
                    event.memberId(),
                    NotificationType.CREDIT_LOW,
                    event.generationId(),
                    "AI 답글이 3회 남았어요",
                    "홈에서 남은 AI 답글 횟수를 확인해 보세요");
        } else if (event.remainingCount() == 0) {
            save(
                    event.memberId(),
                    NotificationType.CREDIT_EXHAUSTED,
                    event.generationId(),
                    "AI 답글을 모두 사용했어요",
                    "남은 AI 답글은 0회예요");
        }
    }

    /** 매월 1일에 한 시간마다 실행한다. 0시에 서버가 꺼져 있었으면 다음 실행 때 알리고, 이미 알린 회원은 건너뛴다. */
    @Scheduled(cron = "0 1 * 1 * *", zone = "Asia/Seoul")
    public void notifyMonthlyRefill() {
        YearMonth month = YearMonth.now(clock);
        Instant monthStart = month.atDay(1).atStartOfDay(clock.getZone()).toInstant();
        for (long memberId : monthlyUsageRepository.findMemberIdsJoinedBefore(monthStart)) {
            save(
                    memberId,
                    NotificationType.MONTHLY_REFILL,
                    month,
                    month.getMonthValue() + "월 AI 답글 30회가 채워졌어요",
                    "매월 1일 0시에 다시 채워져요");
        }
    }

    private void save(
            long memberId, NotificationType type, Object event, String title, String description) {
        String dedupKey = type + ":" + event;
        try {
            notificationCommandService.createNotification(
                    memberId, type, dedupKey, title, description, null);
        } catch (RuntimeException e) {
            log.warn("알림을 저장하지 못했습니다. memberId={}, dedupKey={}", memberId, dedupKey, e);
        }
    }
}
