package com.umc.reply.domain.notification.service.command;

import com.umc.reply.domain.notification.dto.response.NotificationReadAllResponse;
import com.umc.reply.domain.notification.dto.response.NotificationReadResponse;
import com.umc.reply.domain.notification.entity.Notification;
import com.umc.reply.domain.notification.entity.NotificationTarget;
import com.umc.reply.domain.notification.enums.NotificationType;
import com.umc.reply.domain.notification.exception.NotificationErrorCode;
import com.umc.reply.domain.notification.repository.NotificationRepository;
import com.umc.reply.global.exception.BusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationCommandService {

    private final NotificationRepository notificationRepository;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    /**
     * 다른 도메인이 자기 데이터를 저장한 뒤 부른다. 같은 회원에게 같은 dedupKey로 다시 부르면 저장하지 않는다.
     *
     * <p>부르는 쪽의 트랜잭션에 참여하므로 그쪽이 취소되면 알림도 남지 않는다.
     *
     * @param dedupKey 이벤트 하나를 구분하는 값. 예: {@code FEEDBACK_ANSWER:41}
     * @param title 최대 100자
     * @param description 최대 255자. 없으면 null
     * @param target 화면 이동에 필요한 값. 없으면 null
     */
    public void createNotification(
            long memberId,
            NotificationType type,
            String dedupKey,
            String title,
            String description,
            NotificationTarget target) {
        notificationRepository.insertIfAbsent(
                memberId,
                type.name(),
                dedupKey,
                title,
                description,
                target == null ? null : jsonMapper.writeValueAsString(target),
                now());
    }

    public int publishServiceNotice(String title, String description) {
        return notificationRepository.insertServiceNotice(
                "SERVICE_NOTICE:" + UUID.randomUUID(), title, description, now());
    }

    /** 여러 번 읽어도 처음 읽은 시각을 돌려준다. */
    public NotificationReadResponse read(long memberId, long notificationId) {
        Notification notification = findNotification(memberId, notificationId);
        notification.markRead(now());
        return NotificationReadResponse.of(notification, clock.getZone());
    }

    /** 목록에 보이는 최근 1개월 알림만 읽는다. */
    public NotificationReadAllResponse readAll(long memberId) {
        Instant now = now();
        int readCount =
                notificationRepository.markAllRead(
                        memberId, Notification.visibleFrom(now.atZone(clock.getZone())), now);
        return NotificationReadAllResponse.of(readCount, now, clock.getZone());
    }

    public void delete(long memberId, long notificationId) {
        findNotification(memberId, notificationId).delete(now());
    }

    /** 남의 알림과 지운 알림도 없는 알림으로 답한다. */
    private Notification findNotification(long memberId, long notificationId) {
        return notificationRepository
                .findWithLockByIdAndMemberIdAndDeletedAtIsNull(notificationId, memberId)
                .orElseThrow(() -> new BusinessException(NotificationErrorCode.NOT_FOUND));
    }

    /** DB는 마이크로초까지만 저장한다. 처음 응답과 다시 조회한 시각이 같도록 미리 자른다. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
