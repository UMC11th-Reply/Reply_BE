package com.umc.reply.domain.report.controller;

import com.umc.reply.domain.report.controller.docs.ReportControllerDocs;
import com.umc.reply.domain.report.dto.response.ReportListResponse;
import com.umc.reply.domain.report.dto.response.ReportResponse;
import com.umc.reply.domain.report.service.command.ReportCommandService;
import com.umc.reply.domain.report.service.query.ReportQueryService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reports")
public class ReportController implements ReportControllerDocs {

    private final ReportQueryService reportQueryService;
    private final ReportCommandService reportCommandService;

    @Override
    @GetMapping
    public ApiResponse<ReportListResponse> getMyReports(@LoginMemberId long memberId) {
        return ApiResponse.ok(reportQueryService.getMyReports(memberId));
    }

    @Override
    @GetMapping("/{yearMonth}")
    public ApiResponse<ReportResponse> getMyReport(
            @LoginMemberId long memberId, @PathVariable String yearMonth) {
        return ApiResponse.ok(reportQueryService.getMyReport(memberId, yearMonth));
    }

    @Override
    @PatchMapping("/{yearMonth}/read")
    public ApiResponse<Void> read(@LoginMemberId long memberId, @PathVariable String yearMonth) {
        reportCommandService.read(memberId, yearMonth);
        return ApiResponse.ok();
    }
}
