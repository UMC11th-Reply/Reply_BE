package com.umc.reply.domain.reply.dto.response;

import com.umc.reply.domain.reply.enums.ReviewCause;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ReplyListResponse(
        @Schema(description = "조건에 맞는 전체 답글 수", example = "1") long totalCount,
        @Schema(description = "최신순. 없으면 빈 목록") List<ReplyResponse> items,
        @Schema(description = "다음 페이지를 부를 때 그대로 보낼 값. 마지막 페이지면 null", nullable = true)
                String nextCursor,
        @Schema(description = "불만 답글에 있는 원인별 건수. 검색어와 월 또는 기간만 반영하고 많은 순")
                List<CauseCount> causeCounts) {

    @Schema(name = "ReplyCauseCount")
    public record CauseCount(
            @Schema(description = "원인", example = "PACKAGING") ReviewCause cause,
            @Schema(description = "이 원인이 붙은 답글 수", example = "4") long count) {}
}
