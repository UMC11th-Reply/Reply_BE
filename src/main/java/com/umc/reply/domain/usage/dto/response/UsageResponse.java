package com.umc.reply.domain.usage.dto.response;

import com.umc.reply.domain.usage.repository.UsageByDate;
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

    /** usage에는 이번 달 횟수가 줄마다 똑같이 들어 있고, 비어 있지 않다. */
    public static UsageResponse of(YearMonth month, List<UsageByDate> usage) {
        UsageByDate first = usage.getFirst();
        return new UsageResponse(
                month.toString(),
                first.getBaseCount(),
                first.getAdCount(),
                first.getUsedCount(),
                first.getBaseCount() + first.getAdCount() - first.getUsedCount(),
                month.plusMonths(1).atDay(1),
                usage.stream()
                        .filter(daily -> daily.getDate() != null)
                        .map(daily -> new DailyCount(daily.getDate(), daily.getCount()))
                        .toList());
    }
}
