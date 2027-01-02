package com.umc.reply.domain.store.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record NoticeOrderRequest(
        @Schema(description = "끝난 공지까지 내 공지 번호를 모두 한 번씩, 새 순서대로", example = "[10, 12, 7]")
                @NotNull(message = "공지 번호를 보내 주세요.")
                List<@NotNull(message = "공지 번호를 보내 주세요.") Long> noticeIds) {}
