package com.umc.reply.domain.report.entity;

import io.swagger.v3.oas.annotations.media.Schema;

/** 고쳐볼 점. AI가 쓴 문구를 JSON으로 저장한다. */
public record ReportImprovement(
        @Schema(description = "제목", example = "포장 의견이 2건 늘었어요.") String headline,
        @Schema(description = "근거", example = "음료가 샜다는 의견이 있었어요.") String evidence,
        @Schema(description = "공지 추가 화면에 넣을 문구. 40자까지", example = "음료는 뚜껑을 한 번 더 확인하고 보내 드려요.")
                String suggestedNotice) {}
