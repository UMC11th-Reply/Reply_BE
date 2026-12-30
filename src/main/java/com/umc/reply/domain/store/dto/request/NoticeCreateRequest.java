package com.umc.reply.domain.store.dto.request;

import com.umc.reply.domain.store.enums.NoticeInsertion;
import com.umc.reply.global.validation.NoNullCharacter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import org.hibernate.validator.constraints.CodePointLength;

/** 글자 수는 앞뒤 공백을 빼고 센다. */
public record NoticeCreateRequest(
        @Schema(description = "내용", example = "12월 한 달간 음료 주문 시 쿠키를 드려요.", maxLength = 40)
                @NotBlank(message = "내용을 입력해 주세요.")
                @CodePointLength(max = 40, message = "40자까지 쓸 수 있습니다.")
                @NoNullCharacter
                String content,
        @Schema(description = "답글에 넣는 방식", example = "WHEN_RELATED")
                @NotNull(message = "답글에 넣는 방식을 골라 주세요.")
                NoticeInsertion insertion,
        @Schema(description = "맨 위 고정", example = "false") @NotNull(message = "고정 여부를 골라 주세요.")
                Boolean pinned,
        @Schema(description = "시작하는 날. 고정이 아니면 필수", example = "2026-12-29") LocalDate startDate,
        @Schema(description = "끝나는 날. 고정이 아니면 필수", example = "2026-12-31") LocalDate endDate) {

    public NoticeCreateRequest {
        content = content == null ? null : content.strip();
    }
}
