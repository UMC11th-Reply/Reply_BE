package com.umc.reply.domain.notification.dto.response;

import com.umc.reply.domain.notification.entity.Notification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.ZoneId;
import java.util.List;

public record NotificationListResponse(
        @Schema(description = "최근 1개월 알림. 최신순이고 없으면 빈 목록") List<NotificationResponse> items) {

    public static NotificationListResponse of(List<Notification> notifications, ZoneId zone) {
        return new NotificationListResponse(
                notifications.stream()
                        .map(notification -> NotificationResponse.of(notification, zone))
                        .toList());
    }
}
