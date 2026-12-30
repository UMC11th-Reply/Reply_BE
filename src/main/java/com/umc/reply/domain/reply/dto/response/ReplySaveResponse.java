package com.umc.reply.domain.reply.dto.response;

import com.umc.reply.domain.reply.entity.Reply;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

public record ReplySaveResponse(
        @Schema(description = "답글 기록 번호", example = "15") long id,
        @Schema(description = "저장한 시각", example = "2026-12-28T14:00:00+09:00")
                OffsetDateTime createdAt) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    public static ReplySaveResponse from(Reply reply) {
        return new ReplySaveResponse(
                reply.getId(),
                reply.getCreatedAt()
                        .atZone(SEOUL)
                        .toOffsetDateTime()
                        .truncatedTo(ChronoUnit.SECONDS));
    }
}
