package com.umc.reply.domain.store.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.List;

public record NoticeListResponse(
        @Schema(description = "답글에 공지 넣기") boolean enabled,
        @Schema(description = "마지막 수정. 등록한 적이 없으면 null", example = "2026-12-26T10:00:00+09:00")
                OffsetDateTime updatedAt,
        List<NoticeResponse> items) {}
