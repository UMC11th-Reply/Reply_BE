package com.umc.reply.domain.report.service.command;

import com.umc.reply.domain.report.entity.MonthlyReport;
import com.umc.reply.domain.report.port.NonRetryableReportException;
import com.umc.reply.domain.report.port.ReportMaterial;
import com.umc.reply.domain.report.port.ReportWriter;
import com.umc.reply.domain.report.repository.MonthlyReportRepository;
import com.umc.reply.domain.report.service.query.ReportQueryService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 지난달 리포트를 발행하고, 답글이 지워진 리포트의 문구를 다시 만든다.
 *
 * <p>AI는 트랜잭션 밖에서 부른다. 실패하면 기다리는 시간을 두 배씩 늘려 다시 부르고, 정한 횟수를 넘으면 멈춘다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportPublisher {

    /** AI가 바로 실패하면 0시 5분부터 5시 15분까지 부른다. 도착 푸시를 보내는 아침 9시 전에 끝내려고 정한 값이다. */
    private static final int MAX_ATTEMPTS = 6;

    private static final Duration FIRST_WAIT = Duration.ofMinutes(10);

    /** AI 함수가 연결되지 않은 서버에서는 발행하지 않는다. */
    private final ObjectProvider<ReportWriter> reportWriterProvider;

    private final ReportQueryService reportQueryService;
    private final ReportPublishCommandService reportPublishCommandService;
    private final MonthlyReportRepository monthlyReportRepository;
    private final Clock clock;

    /** AI가 실패한 리포트. 서버를 다시 켜면 비워지므로, 원인을 고쳐 배포하면 멈춘 리포트도 다시 만든다. */
    private final Map<Long, Retry> retries = new ConcurrentHashMap<>();

    /** 10분마다 실행한다. 자정에 저장하던 답글이 빠지지 않게 5분부터 시작한다. */
    @Scheduled(cron = "${reply.report.publish-cron:0 5/10 * * * *}")
    public void publish() {
        ReportWriter reportWriter = reportWriterProvider.getIfAvailable();
        if (reportWriter == null) {
            return;
        }
        reportPublishCommandService.prepare(YearMonth.now(clock).minusMonths(1));
        List<MonthlyReport> reports = monthlyReportRepository.findAllByNeedsRefreshTrueOrderById();
        retries.keySet().retainAll(reports.stream().map(MonthlyReport::getId).toList());
        for (MonthlyReport report : reports) {
            try {
                write(report, reportWriter);
            } catch (RuntimeException e) {
                // 예외 메시지에 리뷰가 섞일 수 있어 종류만 남긴다.
                log.warn(
                        "리포트를 만들지 못했습니다. reportId={}, exception={}",
                        report.getId(),
                        NestedExceptionUtils.getMostSpecificCause(e).getClass().getName());
            }
        }
    }

    private void write(MonthlyReport report, ReportWriter reportWriter) {
        long reportId = report.getId();
        ReportMaterial material =
                reportQueryService.getMaterial(
                        report.getStoreId(), YearMonth.parse(report.getYearMonth()));
        if (material.reviews().isEmpty()) {
            reportPublishCommandService.finishWithoutReviews(reportId);
            return;
        }
        Retry retry = retries.get(reportId);
        if (retry == null || !retry.replyIds().equals(material.replyIds())) {
            retry = new Retry(material.replyIds(), 0, Instant.MIN);
        }
        if (now().isBefore(retry.nextAt())) {
            return;
        }
        try {
            reportPublishCommandService.save(reportId, material, reportWriter.write(material));
            // 저장하자마자 답글이 지워져 다시 만들게 되면 처음부터 센다.
            retries.remove(reportId);
        } catch (RuntimeException e) {
            Retry next = retry.fail(now(), !(e instanceof NonRetryableReportException));
            retries.put(reportId, next);
            if (next.isStopped()) {
                log.error("리포트를 더 만들지 않습니다. 원인을 고치고 서버를 다시 켜면 만듭니다. reportId={}", reportId);
            }
            throw e;
        }
    }

    /** 실행이 몇 초 늦어져도 다음 차례를 건너뛰지 않게 분까지만 본다. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MINUTES);
    }

    /**
     * AI가 실패한 횟수와 다시 부를 시각.
     *
     * @param replyIds 자료에 쓴 답글. 지워져서 달라지면 처음부터 다시 센다
     * @param nextAt 더 부르지 않으면 {@link Instant#MAX}
     */
    private record Retry(List<Long> replyIds, int failures, Instant nextAt) {

        Retry fail(Instant now, boolean retryable) {
            int count = failures + 1;
            Instant next =
                    retryable && count < MAX_ATTEMPTS
                            ? now.plus(FIRST_WAIT.multipliedBy(1L << failures))
                            : Instant.MAX;
            return new Retry(replyIds, count, next);
        }

        boolean isStopped() {
            return nextAt.equals(Instant.MAX);
        }
    }
}
