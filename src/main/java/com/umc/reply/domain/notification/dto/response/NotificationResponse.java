package com.umc.reply.domain.notification.dto.response;

import com.umc.reply.domain.notification.entity.Notification;
import com.umc.reply.domain.notification.entity.NotificationTarget;
import com.umc.reply.domain.notification.enums.NotificationType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public record NotificationResponse(
        long id,
        NotificationType type,
        @Schema(description = "제목", example = "12월 리포트가 도착했어요") String title,
        @Schema(description = "설명. 없으면 null", example = "한 달 동안 받은 칭찬과 아쉬운 점을 확인해 보세요")
                String description,
        @Schema(description = "받은 시각", example = "2027-01-01T00:00:00+09:00")
                OffsetDateTime occurredAt,
        @Schema(description = "읽은 시각. 안 읽었으면 null", example = "2027-01-01T09:00:00+09:00")
                OffsetDateTime readAt,
        @Schema(description = "화면 이동에 필요한 값. 없으면 null") NotificationTarget target) {

    public static NotificationResponse of(Notification notification, ZoneId zone) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getDescription(),
                notification.getOccurredAt().atZone(zone).toOffsetDateTime(),
                notification.getReadAt() == null
                        ? null
                        : notification.getReadAt().atZone(zone).toOffsetDateTime(),
                notification.getTarget());
    }
}
