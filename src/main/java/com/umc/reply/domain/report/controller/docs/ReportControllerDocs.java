package com.umc.reply.domain.report.controller.docs;

import com.umc.reply.domain.report.dto.response.ReportListResponse;
import com.umc.reply.domain.report.dto.response.ReportResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;

@Tag(name = "월별 리포트")
public interface ReportControllerDocs {

    String YEAR_MONTH = "\\d{4}-(0[1-9]|1[0-2])";

    @Operation(
            summary = "[E101, G106] 조회 가능한 리포트 목록",
            description =
                    """
                    도착한 리포트를 최신순으로 돌려줍니다. 답글이 없던 달은 리포트를 만들지 않아 목록에 없습니다.
                    조회해도 읽음으로 바뀌지 않습니다.
                    """)
    ApiResponse<ReportListResponse> getMyReports(long memberId);

    @Operation(
            summary = "[E101, G106] 월별 리포트 상세",
            description =
                    """
                    건수는 남아 있는 답글에서 셉니다. 같은 리뷰로 저장한 답글은 1건으로 세고, 리뷰 없이 다듬은 답글은 세지 않습니다.
                    답글을 모두 지운 달은 counts.total이 0입니다. 답글을 지워 문구를 다시 만드는 중이면 summary와 improvement는 null입니다.
                    - 404: REPORT_NOT_FOUND (리포트가 없는 달)
                    """)
    ApiResponse<ReportResponse> getMyReport(
            long memberId,
            @Parameter(description = "대상 월. YYYY-MM", example = "2026-11")
                    @Pattern(regexp = YEAR_MONTH)
                    String yearMonth);

    @Operation(
            summary = "[G106] 리포트 읽음",
            description =
                    """
                    리포트 상세를 화면에 보여 준 뒤 부릅니다. 여러 번 불러도 처음 읽은 시각을 유지합니다.
                    - 404: REPORT_NOT_FOUND (리포트가 없는 달)
                    """)
    ApiResponse<Void> read(
            long memberId,
            @Parameter(description = "대상 월. YYYY-MM", example = "2026-11")
                    @Pattern(regexp = YEAR_MONTH)
                    String yearMonth);
}
