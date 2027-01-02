package com.umc.reply.domain.member.dto.response;

import com.umc.reply.global.external.storage.PresignedUpload;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public record ProfileImageUploadResponse(
        @Schema(description = "프로필 사진으로 저장할 때 보낼 사진 키", example = "profile/1/9d2f.png")
                String imageKey,
        @Schema(description = "사진을 PUT으로 올릴 주소") String uploadUrl,
        @Schema(description = "주소 만료 시각", example = "2026-12-28T14:10:00+09:00")
                OffsetDateTime expiresAt) {

    public static ProfileImageUploadResponse of(
            String imageKey, PresignedUpload upload, ZoneId zone) {
        return new ProfileImageUploadResponse(
                imageKey, upload.url(), upload.expiresAt().atZone(zone).toOffsetDateTime());
    }
}
