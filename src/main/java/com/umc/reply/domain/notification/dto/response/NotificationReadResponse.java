package com.umc.reply.domain.notification.dto.response;

import com.umc.reply.domain.notification.entity.Notification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public record NotificationReadResponse(
        @Schema(description = "처음 읽은 시각", example = "2027-01-01T09:00:00+09:00")
                OffsetDateTime readAt) {

    public static NotificationReadResponse of(Notification notification, ZoneId zone) {
        return new NotificationReadResponse(
                notification.getReadAt().atZone(zone).toOffsetDateTime());
    }
}
