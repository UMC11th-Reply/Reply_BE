package com.umc.reply.domain.report.service.query;

import com.umc.reply.domain.reply.dto.response.MonthlyReviewResponse;
import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.domain.reply.enums.ReviewSituation;
import com.umc.reply.domain.reply.service.query.MonthlyReviewQueryService;
import com.umc.reply.domain.report.dto.response.ReportListResponse;
import com.umc.reply.domain.report.dto.response.ReportResponse;
import com.umc.reply.domain.report.dto.response.ReportResponse.Counts;
import com.umc.reply.domain.report.dto.response.ReportResponse.Issue;
import com.umc.reply.domain.report.dto.response.ReportResponse.MenuReaction;
import com.umc.reply.domain.report.dto.response.ReportResponse.PraiseQuote;
import com.umc.reply.domain.report.dto.response.ReportResponse.RequestCount;
import com.umc.reply.domain.report.dto.response.ReportResponse.SituationCount;
import com.umc.reply.domain.report.entity.MonthlyReport;
import com.umc.reply.domain.report.entity.ReplyInsight;
import com.umc.reply.domain.report.enums.InsightType;
import com.umc.reply.domain.report.enums.MenuSentiment;
import com.umc.reply.domain.report.exception.ReportErrorCode;
import com.umc.reply.domain.report.port.ReportMaterial;
import com.umc.reply.domain.report.repository.MonthlyReportRepository;
import com.umc.reply.domain.report.repository.ReplyInsightRepository;
import com.umc.reply.domain.store.service.query.StoreIdQueryService;
import com.umc.reply.global.exception.BusinessException;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 건수는 저장하지 않고 남아 있는 답글에서 센다. 한 달 답글은 많아도 수백 건이라 모두 읽어 계산한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportQueryService {

    private static final int MAX_ISSUES = 3;
    private static final int MAX_MENUS = 3;
    private static final int MAX_QUOTES = 2;
    private static final int MAX_REQUESTS = 3;

    /** 답글 목록의 원인별 건수와 같은 상황만 센다. */
    private static final Set<ReviewSituation> COMPLAINTS =
            Set.of(ReviewSituation.COMPLAINT, ReviewSituation.SEVERE, ReviewSituation.MALICIOUS);

    private final StoreIdQueryService storeIdQueryService;
    private final MonthlyReviewQueryService monthlyReviewQueryService;
    private final MonthlyReportRepository monthlyReportRepository;
    private final ReplyInsightRepository replyInsightRepository;
    private final Clock clock;

    public ReportListResponse getMyReports(long memberId) {
        long storeId = storeIdQueryService.getMyStoreId(memberId);
        return new ReportListResponse(
                monthlyReportRepository
                        .findAllByStoreIdAndPublishedAtIsNotNullOrderByYearMonthDesc(storeId)
                        .stream()
                        .map(report -> ReportListResponse.Item.of(report, clock.getZone()))
                        .toList());
    }

    /** 문구와 건수가 같은 순간의 답글을 보게 한다. 다른 가게의 리포트도 없는 리포트로 답한다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReportResponse getMyReport(long memberId, String yearMonth) {
        long storeId = storeIdQueryService.getMyStoreId(memberId);
        MonthlyReport report =
                monthlyReportRepository
                        .findByStoreIdAndYearMonthAndPublishedAtIsNotNull(storeId, yearMonth)
                        .orElseThrow(() -> new BusinessException(ReportErrorCode.NOT_FOUND));
        YearMonth month = YearMonth.parse(yearMonth);
        List<MonthlyReviewResponse> reviews = monthlyReviewQueryService.getReviews(storeId, month);
        List<MonthlyReviewResponse> lastReviews = getLastReviews(storeId, month.minusMonths(1));
        List<ReplyInsight> insights =
                replyInsightRepository.findAllByReplyIdIn(
                        reviews.stream().map(MonthlyReviewResponse::replyId).toList());
        // 다시 만드는 중에는 지운 답글의 내용이 남은 문구를 보내지 않는다.
        boolean ready = !report.isNeedsRefresh();
        return new ReportResponse(
                yearMonth,
                ready ? report.getSummary() : null,
                countsOf(reviews),
                lastReviews == null ? null : countsOf(lastReviews),
                situationsOf(reviews),
                topIssuesOf(reviews, lastReviews),
                ready ? report.getImprovement() : null,
                menuReactionsOf(insights),
                praiseQuotesOf(reviews),
                requestsOf(insights));
    }

    /** AI가 문구를 쓸 때 볼 자료. 앱의 리포트와 같은 방법으로 센다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReportMaterial getMaterial(long storeId, YearMonth month) {
        List<MonthlyReviewResponse> reviews = monthlyReviewQueryService.getReviews(storeId, month);
        List<MonthlyReviewResponse> lastReviews = getLastReviews(storeId, month.minusMonths(1));
        return new ReportMaterial(
                month,
                reviews,
                countsOf(reviews),
                lastReviews == null ? null : countsOf(lastReviews),
                situationsOf(reviews),
                topIssuesOf(reviews, lastReviews),
                Stream.concat(
                                reviews.stream(),
                                lastReviews == null ? Stream.empty() : lastReviews.stream())
                        .map(MonthlyReviewResponse::replyId)
                        .toList());
    }

    /** 지난달 답글을 모두 지웠으면 0건이고, 리포트도 없던 달이면 비교할 자료가 없어 null이다. */
    private List<MonthlyReviewResponse> getLastReviews(long storeId, YearMonth lastMonth) {
        List<MonthlyReviewResponse> reviews =
                monthlyReviewQueryService.getReviews(storeId, lastMonth);
        boolean noData =
                reviews.isEmpty()
                        && !monthlyReportRepository
                                .existsByStoreIdAndYearMonthAndPublishedAtIsNotNull(
                                        storeId, lastMonth.toString());
        return noData ? null : reviews;
    }

    private static Counts countsOf(List<MonthlyReviewResponse> reviews) {
        long praise = countOf(reviews, ReviewSituation.PRAISE);
        return new Counts(reviews.size(), praise, reviews.size() - praise);
    }

    private static List<SituationCount> situationsOf(List<MonthlyReviewResponse> reviews) {
        return Arrays.stream(ReviewSituation.values())
                .map(situation -> new SituationCount(situation, countOf(reviews, situation)))
                .toList();
    }

    private static long countOf(List<MonthlyReviewResponse> reviews, ReviewSituation situation) {
        return reviews.stream().filter(review -> review.situation() == situation).count();
    }

    private static List<Issue> topIssuesOf(
            List<MonthlyReviewResponse> reviews, List<MonthlyReviewResponse> lastReviews) {
        Map<ReviewCause, Long> lastCounts =
                lastReviews == null ? null : countBy(causesOf(lastReviews));
        return countBy(causesOf(reviews)).entrySet().stream()
                .map(cause ->
                        new Issue(
                                cause.getKey(),
                                cause.getValue(),
                                lastCounts == null
                                        ? null
                                        : lastCounts.getOrDefault(cause.getKey(), 0L)))
                .sorted(
                        Comparator.comparingLong(Issue::count)
                                .reversed()
                                .thenComparing(Issue::cause))
                .limit(MAX_ISSUES)
                .toList();
    }

    private static Stream<ReviewCause> causesOf(List<MonthlyReviewResponse> reviews) {
        return reviews.stream()
                .filter(review -> COMPLAINTS.contains(review.situation()))
                .flatMap(review -> review.causes().stream());
    }

    private static List<MenuReaction> menuReactionsOf(List<ReplyInsight> insights) {
        Map<String, List<ReplyInsight>> menus =
                insights.stream()
                        .filter(insight -> insight.getType() == InsightType.MENU)
                        .collect(Collectors.groupingBy(ReplyInsight::getLabel));
        return menus.entrySet().stream()
                .map(menu ->
                        new MenuReaction(
                                menu.getKey(),
                                countOf(menu.getValue(), MenuSentiment.GOOD),
                                countOf(menu.getValue(), MenuSentiment.BAD)))
                .sorted(
                        Comparator.comparingLong(MenuReaction::good)
                                .reversed()
                                .thenComparing(MenuReaction::menu))
                .limit(MAX_MENUS)
                .toList();
    }

    private static long countOf(List<ReplyInsight> insights, MenuSentiment sentiment) {
        return insights.stream().filter(insight -> insight.getSentiment() == sentiment).count();
    }

    /** 개인정보를 지워 빈 글이 된 리뷰는 보여 줄 말이 없어 뺀다. */
    private static List<PraiseQuote> praiseQuotesOf(List<MonthlyReviewResponse> reviews) {
        return reviews.stream()
                .filter(review -> review.situation() == ReviewSituation.PRAISE)
                .filter(review -> !review.review().isBlank())
                .limit(MAX_QUOTES)
                .map(review ->
                        new PraiseQuote(
                                review.replyId(),
                                review.review(),
                                review.rating(),
                                review.createdAt()))
                .toList();
    }

    private static List<RequestCount> requestsOf(List<ReplyInsight> insights) {
        return countBy(
                        insights.stream()
                                .filter(insight -> insight.getType() == InsightType.REQUEST)
                                .map(ReplyInsight::getLabel))
                .entrySet()
                .stream()
                .map(request -> new RequestCount(request.getKey(), request.getValue()))
                .sorted(
                        Comparator.comparingLong(RequestCount::count)
                                .reversed()
                                .thenComparing(RequestCount::label))
                .limit(MAX_REQUESTS)
                .toList();
    }

    private static <T> Map<T, Long> countBy(Stream<T> values) {
        return values.collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }
}
