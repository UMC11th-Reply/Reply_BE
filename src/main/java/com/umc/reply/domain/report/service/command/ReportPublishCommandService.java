package com.umc.reply.domain.report.service.command;

import com.umc.reply.domain.notification.entity.NotificationTarget;
import com.umc.reply.domain.notification.enums.NotificationType;
import com.umc.reply.domain.notification.service.command.NotificationCommandService;
import com.umc.reply.domain.reply.dto.response.MonthlyReviewResponse;
import com.umc.reply.domain.reply.service.query.MonthlyReviewQueryService;
import com.umc.reply.domain.report.entity.MonthlyReport;
import com.umc.reply.domain.report.entity.ReplyInsight;
import com.umc.reply.domain.report.port.ReportDraft;
import com.umc.reply.domain.report.port.ReportMaterial;
import com.umc.reply.domain.report.repository.MonthlyReportRepository;
import com.umc.reply.domain.report.repository.ReplyInsightRepository;
import com.umc.reply.domain.store.service.query.StoreIdQueryService;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ReportPublishCommandService {

    private final StoreIdQueryService storeIdQueryService;
    private final MonthlyReviewQueryService monthlyReviewQueryService;
    private final NotificationCommandService notificationCommandService;
    private final MonthlyReportRepository monthlyReportRepository;
    private final ReplyInsightRepository replyInsightRepository;
    private final Clock clock;

    /** 그 달의 리뷰가 있는 가게마다 발행할 리포트를 만든다. 이미 있는 리포트는 바꾸지 않는다. */
    public void prepare(YearMonth month) {
        List<Long> storeIds = monthlyReviewQueryService.getReviewedStoreIds(month);
        if (!storeIds.isEmpty()) {
            monthlyReportRepository.insertAllIfAbsent(
                    storeIds.toArray(Long[]::new), month.toString());
        }
    }

    /** 문구를 저장하고, 처음 만든 리포트면 도착시킨다. 그사이 답글이 지워졌으면 저장하지 않는다. */
    public void save(long reportId, ReportMaterial material, ReportDraft draft) {
        if (!monthlyReviewQueryService.keepAll(material.replyIds())) {
            return;
        }
        monthlyReportRepository
                .findPendingForUpdate(reportId)
                .ifPresent(report -> {
                    replaceInsights(material, draft);
                    report.write(draft.summary(), draft.improvement());
                    if (!report.isPublished()) {
                        report.publish(clock.instant());
                        notifyArrival(report);
                    }
                });
    }

    /** 리뷰를 모두 지운 달이다. 도착한 리포트는 문구 없이 두고, 도착하기 전이면 발행하지 않는다. */
    public void finishWithoutReviews(long reportId) {
        monthlyReportRepository
                .findPendingForUpdate(reportId)
                .ifPresent(report -> {
                    if (report.isPublished()) {
                        report.write(null, null);
                    } else {
                        monthlyReportRepository.delete(report);
                    }
                });
    }

    /** AI가 자료에 없는 답글 번호를 돌려주면 버린다. */
    private void replaceInsights(ReportMaterial material, ReportDraft draft) {
        Set<Long> replyIds =
                material.reviews().stream()
                        .map(MonthlyReviewResponse::replyId)
                        .collect(Collectors.toSet());
        replyInsightRepository.deleteAllByReplyIdIn(replyIds);
        replyInsightRepository.saveAll(
                draft.insights().stream()
                        .filter(insight -> replyIds.contains(insight.replyId()))
                        .distinct()
                        .map(insight ->
                                ReplyInsight.of(
                                        insight.replyId(),
                                        insight.type(),
                                        insight.label(),
                                        insight.sentiment()))
                        .toList());
    }

    private void notifyArrival(MonthlyReport report) {
        YearMonth month = YearMonth.parse(report.getYearMonth());
        notificationCommandService.createNotification(
                storeIdQueryService.getMemberId(report.getStoreId()),
                NotificationType.MONTHLY_REPORT,
                NotificationType.MONTHLY_REPORT + ":" + month,
                month.getMonthValue() + "월 리포트가 도착했어요",
                "한 달 동안 받은 칭찬과 아쉬운 점을 확인해 보세요",
                NotificationTarget.report(month));
    }
}
