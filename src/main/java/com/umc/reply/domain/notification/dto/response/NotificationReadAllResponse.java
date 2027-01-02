package com.umc.reply.domain.notification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public record NotificationReadAllResponse(
        @Schema(description = "이번 요청으로 새로 읽은 알림 수", example = "3") int readCount,
        @Schema(description = "이번 처리의 기준 시각", example = "2027-01-01T09:00:00+09:00")
                OffsetDateTime readAt) {

    public static NotificationReadAllResponse of(int readCount, Instant readAt, ZoneId zone) {
        return new NotificationReadAllResponse(readCount, readAt.atZone(zone).toOffsetDateTime());
    }
}
