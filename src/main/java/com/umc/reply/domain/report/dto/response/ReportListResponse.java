package com.umc.reply.domain.report.dto.response;

import com.umc.reply.domain.report.entity.MonthlyReport;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

public record ReportListResponse(
        @Schema(description = "도착한 리포트. 최신순이고 없으면 빈 목록") List<Item> items) {

    @Schema(name = "ReportItem")
    public record Item(
            @Schema(description = "대상 월", example = "2026-11") String yearMonth,
            @Schema(description = "도착한 시각", example = "2026-12-01T00:00:00+09:00")
                    OffsetDateTime publishedAt,
            @Schema(description = "아직 읽지 않았으면 true", example = "true") boolean isNew) {

        public static Item of(MonthlyReport report, ZoneId zone) {
            return new Item(
                    report.getYearMonth(),
                    report.getPublishedAt().atZone(zone).toOffsetDateTime(),
                    report.getReadAt() == null);
        }
    }
}
