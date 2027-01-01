package com.umc.reply.domain.reply.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record ReplyDeleteAllResponse(
        @Schema(description = "지운 답글 수", example = "2") int deletedCount) {}
