package com.umc.reply.domain.reply.dto.request;

import com.umc.reply.domain.reply.enums.ReplyFilter;
import com.umc.reply.domain.reply.enums.ReviewCause;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.Objects;

/** 보낸 조건은 모두 맞아야 한다. 월과 날짜는 어느 값이 틀렸는지 답하려고 글로 받아 Service에서 읽는다. */
public record ReplySearchRequest(
        @Schema(description = "리뷰나 답글에 들어 있는 말. 대소문자는 구분하지 않음")
                @Pattern(regexp = "[^\\x00]*", message = "쓸 수 없는 문자가 있습니다.")
                String keyword,
        @Schema(description = "여러 개를 보내면 하나라도 맞는 답글. 불만은 COMPLAINT, SEVERE, MALICIOUS를 함께 보냄")
                List<ReplyFilter> filters,
        @Schema(description = "원인 하나") ReviewCause cause,
        @Schema(description = "저장한 달(한국 시간). YYYY-MM이고 기간과 함께 보낼 수 없음") String yearMonth,
        @Schema(description = "시작일(한국 시간). YYYY-MM-DD이고 종료일과 함께 보냄. 오늘까지") String startDate,
        @Schema(description = "종료일(한국 시간). YYYY-MM-DD이고 당일을 포함함. 오늘까지") String endDate,
        @Schema(description = "한 번에 받을 건수. 100건까지", defaultValue = "20")
                @Positive(message = "1 이상이어야 합니다.")
                Integer size,
        @Schema(description = "받은 nextCursor. 첫 페이지는 보내지 않음") String cursor) {

    public ReplySearchRequest {
        filters = filters == null ? List.of() : filters.stream().filter(Objects::nonNull).toList();
        size = size == null ? 20 : size;
    }
}
