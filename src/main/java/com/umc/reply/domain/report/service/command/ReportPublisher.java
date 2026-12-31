package com.umc.reply.domain.report.service.command;

import com.umc.reply.domain.report.entity.MonthlyReport;
import com.umc.reply.domain.report.port.ReportMaterial;
import com.umc.reply.domain.report.port.ReportWriter;
import com.umc.reply.domain.report.repository.MonthlyReportRepository;
import com.umc.reply.domain.report.service.query.ReportQueryService;
import java.time.Clock;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 지난달 리포트를 발행하고, 답글이 지워진 리포트의 문구를 다시 만든다.
 *
 * <p>AI는 트랜잭션 밖에서 부른다. 만들지 못한 리포트는 그대로 두고 다음 실행 때 다시 만든다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportPublisher {

    /** AI 함수가 연결되지 않은 서버에서는 발행하지 않는다. */
    private final ObjectProvider<ReportWriter> reportWriterProvider;

    private final ReportQueryService reportQueryService;
    private final ReportPublishCommandService reportPublishCommandService;
    private final MonthlyReportRepository monthlyReportRepository;
    private final Clock clock;

    /** 10분마다 실행한다. 자정에 저장하던 답글이 빠지지 않게 5분부터 시작한다. */
    @Scheduled(cron = "${reply.report.publish-cron:0 5/10 * * * *}")
    public void publish() {
        ReportWriter reportWriter = reportWriterProvider.getIfAvailable();
        if (reportWriter == null) {
            return;
        }
        reportPublishCommandService.prepare(YearMonth.now(clock).minusMonths(1));
        for (MonthlyReport report : monthlyReportRepository.findAllByNeedsRefreshTrueOrderById()) {
            try {
                write(report, reportWriter);
            } catch (RuntimeException e) {
                // 예외 메시지에 리뷰가 섞일 수 있어 종류만 남긴다.
                log.warn(
                        "리포트를 만들지 못했습니다. reportId={}, exception={}",
                        report.getId(),
                        e.getClass().getName());
            }
        }
    }

    private void write(MonthlyReport report, ReportWriter reportWriter) {
        ReportMaterial material =
                reportQueryService.getMaterial(
                        report.getStoreId(), YearMonth.parse(report.getYearMonth()));
        if (material.reviews().isEmpty()) {
            reportPublishCommandService.finishWithoutReviews(report.getId());
            return;
        }
        reportPublishCommandService.save(report.getId(), material, reportWriter.write(material));
    }
}
