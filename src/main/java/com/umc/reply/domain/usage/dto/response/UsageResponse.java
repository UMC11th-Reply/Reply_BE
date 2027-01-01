package com.umc.reply.domain.usage.dto.response;

import com.umc.reply.domain.usage.repository.UsageSnapshot;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

public record UsageResponse(
        @Schema(description = "이번 달 (한국 시간)", example = "2026-12") String yearMonth,
        @Schema(description = "기본 횟수", example = "30") int baseCount,
        @Schema(description = "광고로 받은 횟수", example = "5") int adCount,
        @Schema(description = "사용한 횟수. 생성 중인 횟수 포함", example = "14") int usedCount,
        @Schema(description = "기본 + 광고 - 사용", example = "21") int remainingCount,
        @Schema(description = "다음에 기본 횟수로 채워지는 날", example = "2027-01-01") LocalDate nextResetDate,
        @Schema(description = "날짜별 사용. 쓰지 않은 날은 빠짐") List<DailyCount> dailyCounts) {

    public record DailyCount(LocalDate date, int count) {}

    public static UsageResponse of(List<UsageSnapshot> rows) {
        UsageSnapshot usage = rows.getFirst();
        return new UsageResponse(
                usage.getYearMonth(),
                usage.getBaseCount(),
                usage.getAdCount(),
                usage.getUsedCount(),
                usage.getBaseCount() + usage.getAdCount() - usage.getUsedCount(),
                YearMonth.parse(usage.getYearMonth()).plusMonths(1).atDay(1),
                rows.stream()
                        .filter(daily -> daily.getDate() != null)
                        .map(daily -> new DailyCount(daily.getDate(), daily.getCount()))
                        .toList());
    }
}
