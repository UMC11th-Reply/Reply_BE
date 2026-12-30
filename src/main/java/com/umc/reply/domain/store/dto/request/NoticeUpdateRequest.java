package com.umc.reply.domain.store.dto.request;

import com.umc.reply.domain.store.enums.NoticeInsertion;
import com.umc.reply.global.validation.NoNullCharacter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.hibernate.validator.constraints.CodePointLength;

/** 안 보낸 값과 null은 그대로 둔다. 글자 수는 앞뒤 공백을 빼고 센다. */
public record NoticeUpdateRequest(
        @Schema(description = "내용", example = "텀블러를 가져오시면 할인해 드려요.", maxLength = 40)
                @Size(min = 1, message = "내용을 입력해 주세요.")
                @CodePointLength(max = 40, message = "40자까지 쓸 수 있습니다.")
                @NoNullCharacter
                String content,
        @Schema(description = "답글에 넣는 방식", example = "WHEN_RELATED") NoticeInsertion insertion,
        @Schema(description = "맨 위 고정. true면 날짜를 지우고, false로 바꾸면 날짜도 같이 보냄", example = "false")
                Boolean pinned,
        @Schema(description = "시작하는 날", example = "2026-12-29") LocalDate startDate,
        @Schema(description = "끝나는 날", example = "2027-01-31") LocalDate endDate) {

    public NoticeUpdateRequest {
        content = content == null ? null : content.strip();
    }
}
