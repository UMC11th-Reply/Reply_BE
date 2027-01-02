package com.umc.reply.domain.notification.service.query;

import com.umc.reply.domain.notification.dto.response.NotificationListResponse;
import com.umc.reply.domain.notification.entity.Notification;
import com.umc.reply.domain.notification.repository.NotificationRepository;
import java.time.Clock;
import java.time.ZonedDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationQueryService {

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    /** 최근 1개월 알림을 최신순으로 돌려준다. 조회해도 읽음 상태는 바뀌지 않는다. */
    public NotificationListResponse getMyNotifications(long memberId) {
        return NotificationListResponse.of(
                notificationRepository.findVisible(
                        memberId, Notification.visibleFrom(ZonedDateTime.now(clock))),
                clock.getZone());
    }
}
