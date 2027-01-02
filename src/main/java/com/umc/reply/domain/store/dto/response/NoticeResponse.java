package com.umc.reply.domain.store.dto.response;

import com.umc.reply.domain.store.entity.StoreNotice;
import com.umc.reply.domain.store.enums.NoticeInsertion;
import com.umc.reply.domain.store.enums.NoticeStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record NoticeResponse(
        long id,
        String content,
        NoticeInsertion insertion,
        boolean pinned,
        @Schema(description = "시작하는 날. 고정이면 null") LocalDate startDate,
        @Schema(description = "끝나는 날. 고정이면 null") LocalDate endDate,
        @Schema(description = "오늘(한국 날짜) 기준 상태") NoticeStatus status) {

    public static NoticeResponse of(StoreNotice notice, LocalDate today) {
        return new NoticeResponse(
                notice.getId(),
                notice.getContent(),
                notice.getInsertion(),
                notice.isPinned(),
                notice.getStartDate(),
                notice.getEndDate(),
                notice.statusOn(today));
    }
}
