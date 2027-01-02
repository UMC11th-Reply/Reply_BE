package com.umc.reply.domain.feedback.dto.response;

import com.umc.reply.global.external.storage.PresignedUpload;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public record FeedbackImageUploadResponse(
        @Schema(description = "문의를 등록할 때 보낼 사진 키", example = "feedback/1/9d2f.png") String imageKey,
        @Schema(description = "사진을 PUT으로 올릴 주소") String uploadUrl,
        @Schema(description = "주소 만료 시각", example = "2026-12-28T14:10:00+09:00")
                OffsetDateTime expiresAt) {

    public static FeedbackImageUploadResponse of(
            String imageKey, PresignedUpload upload, ZoneId zone) {
        return new FeedbackImageUploadResponse(
                imageKey, upload.url(), upload.expiresAt().atZone(zone).toOffsetDateTime());
    }
}
