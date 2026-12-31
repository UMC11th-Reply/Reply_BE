package com.umc.reply.domain.notification.dto.response;

import com.umc.reply.domain.notification.entity.DeviceToken;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public record DeviceTokenResponse(
        @Schema(description = "기기 토큰 번호", example = "3") long id,
        @Schema(description = "마지막 등록 시각", example = "2026-12-28T14:07:00+09:00")
                OffsetDateTime updatedAt) {

    public static DeviceTokenResponse of(DeviceToken deviceToken, ZoneId zone) {
        return new DeviceTokenResponse(
                deviceToken.getId(), deviceToken.getUpdatedAt().atZone(zone).toOffsetDateTime());
    }
}
