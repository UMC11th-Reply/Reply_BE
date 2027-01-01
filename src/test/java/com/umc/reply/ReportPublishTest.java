package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.reply.dto.response.MonthlyReviewResponse;
import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.domain.reply.service.query.MonthlyReviewQueryService;
import com.umc.reply.domain.report.dto.response.ReportResponse.Counts;
import com.umc.reply.domain.report.dto.response.ReportResponse.Issue;
import com.umc.reply.domain.report.entity.ReportImprovement;
import com.umc.reply.domain.report.enums.InsightType;
import com.umc.reply.domain.report.enums.MenuSentiment;
import com.umc.reply.domain.report.port.NonRetryableReportException;
import com.umc.reply.domain.report.port.ReportDraft;
import com.umc.reply.domain.report.port.ReportDraft.Insight;
import com.umc.reply.domain.report.port.ReportMaterial;
import com.umc.reply.domain.report.port.ReportWriter;
import com.umc.reply.domain.report.service.command.ReportPublisher;
import java.sql.Connection;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "reply.report.publish-cron=-")
@AutoConfigureMockMvc
class ReportPublishTest {

    private static final String REPORTS = "/api/v1/reports";
    private static final String DECEMBER = REPORTS + "/2026-12";
    private static final String NOTIFICATIONS = "/api/v1/notifications";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private ReportPublisher reportPublisher;
    @Autowired private ApplicationContext context;
    @MockitoSpyBean private MonthlyReviewQueryService monthlyReviewQueryService;
    @MockitoBean private ReportWriter reportWriter;
    @MockitoBean private Clock clock;

    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        setNow("2027-01-01T00:05:00+09:00");
        writes("라떼 칭찬이 많았어요.");
        jdbc.sql("DELETE FROM store").update();
        memberId = createMember();
    }

    @Test
    @DisplayName("지난달 리포트를 발행하고 도착을 알린다")
    void publish() throws Exception {
        // given
        long praise = add("2026-12-01T00:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        long request = add("2026-12-31T23:59:59+09:00", "얼음 적게 주세요.", "REQUEST");
        writes(
                "라떼 칭찬이 많았어요.",
                new Insight(praise, InsightType.MENU, "라떼", MenuSentiment.GOOD),
                new Insight(request, InsightType.REQUEST, "얼음 적게", null));

        // when
        reportPublisher.publish();

        // then
        expectData(
                call(get(REPORTS)),
                """
                {"items":[
                  {"yearMonth":"2026-12","publishedAt":"2027-01-01T00:05:00+09:00","isNew":true}]}
                """);
        call(get(DECEMBER))
                .andExpect(jsonPath("$.data.summary").value("라떼 칭찬이 많았어요."))
                .andExpect(jsonPath("$.data.counts.total").value(2))
                .andExpect(jsonPath("$.data.improvement.headline").value("포장 의견이 늘었어요."))
                .andExpect(jsonPath("$.data.improvement.evidence").value("음료가 샜다는 의견이 있었어요."))
                .andExpect(jsonPath("$.data.improvement.suggestedNotice").value("뚜껑을 한 번 더 확인할게요."))
                .andExpect(jsonPath("$.data.menuReactions[0].menu").value("라떼"))
                .andExpect(jsonPath("$.data.menuReactions[0].good").value(1))
                .andExpect(jsonPath("$.data.requests[0].label").value("얼음 적게"));
        call(get(NOTIFICATIONS))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].type").value("MONTHLY_REPORT"))
                .andExpect(jsonPath("$.data.items[0].title").value("12월 리포트가 도착했어요"))
                .andExpect(
                        jsonPath("$.data.items[0].description")
                                .value("한 달 동안 받은 칭찬과 아쉬운 점을 확인해 보세요"))
                .andExpect(
                        jsonPath("$.data.items[0].occurredAt").value("2027-01-01T00:05:00+09:00"))
                .andExpect(jsonPath("$.data.items[0].target.yearMonth").value("2026-12"));
    }

    @Test
    @DisplayName("AI에게 이달의 리뷰와 앱에 보이는 건수를 넘긴다")
    void material() {
        // given
        add("2026-11-30T23:59:59+09:00", "포장이 뜯겼어요.", "COMPLAINT", "PACKAGING");
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        add("2026-12-06T12:00:00+09:00", "음료가 샜어요.", "COMPLAINT", "PACKAGING");
        long last = add("2026-12-07T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        add("2026-12-08T12:00:00+09:00", null, null);
        add("2027-01-01T00:00:00+09:00", "새해에도 맛있어요.", "PRAISE");

        // when
        reportPublisher.publish();

        // then
        ReportMaterial material = lastMaterial();
        assertThat(material.yearMonth()).isEqualTo(YearMonth.of(2026, 12));
        assertThat(material.reviews())
                .extracting(MonthlyReviewResponse::review)
                .containsExactly("라떼 향이 좋아요.", "음료가 샜어요.");
        assertThat(material.reviews().getFirst().replyId()).isEqualTo(last);
        assertThat(material.counts()).isEqualTo(new Counts(2, 1, 1));
        assertThat(material.previousCounts()).isEqualTo(new Counts(1, 0, 1));
        assertThat(material.topIssues()).containsExactly(new Issue(ReviewCause.PACKAGING, 1, 1L));
    }

    @Test
    @DisplayName("AI는 트랜잭션 밖에서 부른다")
    void outsideTransaction() throws Exception {
        // given
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        AtomicBoolean inTransaction = new AtomicBoolean(true);
        willAnswer(
                        call -> {
                            inTransaction.set(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            return draft("라떼 칭찬이 많았어요.");
                        })
                .given(reportWriter)
                .write(any());

        // when
        reportPublisher.publish();

        // then
        assertThat(inTransaction).isFalse();
        expectArrival("2027-01-01T00:05:00+09:00");
    }

    @Test
    @DisplayName("여러 번 실행해도 AI를 다시 부르지 않고, 리포트와 알림은 하나씩만 남는다")
    void once() throws Exception {
        // given
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");

        // when
        reportPublisher.publish();
        setNow("2027-01-02T00:05:00+09:00");
        reportPublisher.publish();

        // then
        then(reportWriter).should(times(1)).write(any());
        expectArrival("2027-01-01T00:05:00+09:00");
    }

    @Test
    @DisplayName("지난달 리뷰가 없는 가게는 발행하지 않는다")
    void noReviews() throws Exception {
        // given
        add("2026-11-30T23:59:59+09:00", "라떼 향이 좋아요.", "PRAISE");
        add("2026-12-05T12:00:00+09:00", null, null);
        add("2027-01-01T00:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");

        // when
        reportPublisher.publish();

        // then
        then(reportWriter).should(never()).write(any());
        expectNoArrival();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("한 가게가 실패해도 다른 가게는 발행하고, 실패한 가게는 다음에 다시 만든다")
    void failure(CapturedOutput output) throws Exception {
        // given
        String review = "라떼 향이 좋아요.";
        add("2026-12-05T12:00:00+09:00", review, "PRAISE");
        long failed = memberId;
        memberId = createMember();
        add("2026-12-05T12:00:00+09:00", "음료가 샜어요.", "COMPLAINT");
        willAnswer(
                        call -> {
                            ReportMaterial material = call.getArgument(0);
                            if (material.reviews().getFirst().review().equals(review)) {
                                throw new IllegalStateException(review);
                            }
                            return draft("음료 의견이 있었어요.");
                        })
                .given(reportWriter)
                .write(any());

        // when
        reportPublisher.publish();

        // then
        expectArrival("2027-01-01T00:05:00+09:00");
        memberId = failed;
        expectNoArrival();
        assertThat(output).contains("java.lang.IllegalStateException").doesNotContain(review);

        // when
        writes("라떼 칭찬이 많았어요.");
        setNow("2027-01-01T00:15:00+09:00");
        reportPublisher.publish();

        // then
        expectArrival("2027-01-01T00:15:00+09:00");
    }

    @Test
    @DisplayName("같은 자료로 계속 실패하면 두 배씩 기다리며 6번까지만 부르고 그 뒤에는 건너뛴다")
    void retryLimit() throws Exception {
        // given
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        List<LocalTime> calledAt = new ArrayList<>();
        willAnswer(
                        call -> {
                            calledAt.add(LocalTime.ofInstant(clock.instant(), clock.getZone()));
                            throw new IllegalStateException();
                        })
                .given(reportWriter)
                .write(any());

        // when
        setNow("2027-01-01T00:05:03+09:00");
        reportPublisher.publish();
        OffsetDateTime end = OffsetDateTime.parse("2027-01-02T00:05:00+09:00");
        for (OffsetDateTime now = OffsetDateTime.parse("2027-01-01T00:15:00+09:00");
                now.isBefore(end);
                now = now.plusMinutes(10)) {
            setNow(now.toString());
            reportPublisher.publish();
        }

        // then
        assertThat(calledAt)
                .containsExactly(
                        LocalTime.of(0, 5, 3),
                        LocalTime.of(0, 15),
                        LocalTime.of(0, 35),
                        LocalTime.of(1, 15),
                        LocalTime.of(2, 35),
                        LocalTime.of(5, 15));
        expectNoArrival();
    }

    @Test
    @DisplayName("AI가 늦게 실패하면 실패한 때부터 기다린다")
    void slowFailure() throws Exception {
        // given
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        willAnswer(
                        call -> {
                            setNow("2027-01-01T00:20:00+09:00");
                            throw new IllegalStateException();
                        })
                .given(reportWriter)
                .write(any());
        reportPublisher.publish();

        // when
        setNow("2027-01-01T00:25:00+09:00");
        reportPublisher.publish();

        // then
        then(reportWriter).should(times(1)).write(any());

        // when
        writes("라떼 칭찬이 많았어요.");
        setNow("2027-01-01T00:35:00+09:00");
        reportPublisher.publish();

        // then
        expectArrival("2027-01-01T00:35:00+09:00");
    }

    @Test
    @DisplayName("성공하고 나서 다시 만들게 되면 실패 횟수를 처음부터 센다")
    void retryAfterSuccess() throws Exception {
        // given
        long deleted = add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        add("2026-12-06T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        ReportDraft draft = draft("라떼 칭찬이 많았어요.");
        given(reportWriter.write(any()))
                .willThrow(new IllegalStateException())
                .willReturn(draft)
                .willThrow(new IllegalStateException())
                .willReturn(draft);
        reportPublisher.publish();
        setNow("2027-01-01T00:15:00+09:00");
        reportPublisher.publish();
        call(delete("/api/v1/replies/" + deleted)).andExpect(status().isOk());

        // when
        setNow("2027-01-01T00:25:00+09:00");
        reportPublisher.publish();
        setNow("2027-01-01T00:35:00+09:00");
        reportPublisher.publish();

        // then
        then(reportWriter).should(times(4)).write(any());
        assertThat(needsRefresh()).isFalse();
    }

    @Test
    @DisplayName("다시 불러도 소용없는 실패면 한 번만 부르고, 서버를 다시 켜면 다시 부른다")
    void nonRetryable() throws Exception {
        // given
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        willThrow(new NonRetryableReportException(new IllegalStateException()))
                .given(reportWriter)
                .write(any());

        // when
        reportPublisher.publish();
        setNow("2027-01-02T00:05:00+09:00");
        reportPublisher.publish();

        // then
        then(reportWriter).should(times(1)).write(any());
        expectNoArrival();

        // when
        writes("라떼 칭찬이 많았어요.");
        context.getAutowireCapableBeanFactory().createBean(ReportPublisher.class).publish();

        // then
        expectArrival("2027-01-02T00:05:00+09:00");
    }

    @Test
    @DisplayName("멈춘 리포트도 답글이 지워지면 남은 답글로 다시 만든다")
    void deletedAfterStop() throws Exception {
        // given
        long deleted = add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        add("2026-12-06T12:00:00+09:00", "음료가 샜어요.", "COMPLAINT");
        willThrow(new NonRetryableReportException(new IllegalStateException()))
                .given(reportWriter)
                .write(any());
        reportPublisher.publish();
        call(delete("/api/v1/replies/" + deleted)).andExpect(status().isOk());

        // when
        writes("음료 의견이 있었어요.");
        reportPublisher.publish();

        // then
        expectArrival("2027-01-01T00:05:00+09:00");
    }

    @Test
    @DisplayName("답글을 지우면 남은 답글로 문구를 다시 만들고, 도착과 읽은 시각은 그대로 둔다")
    void refresh() throws Exception {
        // given
        long deleted = add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        long left = add("2026-12-06T12:00:00+09:00", "음료가 샜어요.", "COMPLAINT");
        writes("라떼 칭찬이 많았어요.", new Insight(left, InsightType.MENU, "라떼", MenuSentiment.BAD));
        reportPublisher.publish();
        call(patch(DECEMBER + "/read")).andExpect(status().isOk());
        call(delete("/api/v1/replies/" + deleted)).andExpect(status().isOk());
        writes("음료 의견이 있었어요.", new Insight(left, InsightType.MENU, "음료", MenuSentiment.BAD));

        // when
        setNow("2027-01-02T00:05:00+09:00");
        reportPublisher.publish();

        // then
        assertThat(lastMaterial().reviews())
                .extracting(MonthlyReviewResponse::replyId)
                .containsExactly(left);
        call(get(DECEMBER))
                .andExpect(jsonPath("$.data.summary").value("음료 의견이 있었어요."))
                .andExpect(jsonPath("$.data.menuReactions.length()").value(1))
                .andExpect(jsonPath("$.data.menuReactions[0].menu").value("음료"));
        expectData(
                call(get(REPORTS)),
                """
                {"items":[
                  {"yearMonth":"2026-12","publishedAt":"2027-01-01T00:05:00+09:00","isNew":false}]}
                """);
        call(get(NOTIFICATIONS)).andExpect(jsonPath("$.data.items.length()").value(1));
    }

    @Test
    @DisplayName("지난달 답글을 지우면 비교하는 다음 달 문구도 다시 만든다")
    void refreshNextMonth() throws Exception {
        // given
        long november = add("2026-11-05T12:00:00+09:00", "포장이 뜯겼어요.", "COMPLAINT", "PACKAGING");
        add("2026-11-06T12:00:00+09:00", "쿠키가 맛있어요.", "PRAISE");
        setNow("2026-12-01T00:05:00+09:00");
        reportPublisher.publish();
        add("2026-12-05T12:00:00+09:00", "음료가 샜어요.", "COMPLAINT", "PACKAGING");
        setNow("2027-01-01T00:05:00+09:00");
        reportPublisher.publish();
        assertThat(lastMaterial().previousCounts()).isEqualTo(new Counts(2, 1, 1));
        call(delete("/api/v1/replies/" + november)).andExpect(status().isOk());

        // when
        reportPublisher.publish();

        // then
        then(reportWriter).should(times(4)).write(any());
        assertThat(lastMaterial().yearMonth()).isEqualTo(YearMonth.of(2026, 12));
        assertThat(lastMaterial().previousCounts()).isEqualTo(new Counts(1, 1, 0));
        assertThat(lastMaterial().topIssues())
                .containsExactly(new Issue(ReviewCause.PACKAGING, 1, 0L));
    }

    @Test
    @DisplayName("도착한 뒤 리뷰를 모두 지우면 AI를 부르지 않고 문구 없이 끝낸다")
    void allDeleted() throws Exception {
        // given
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        reportPublisher.publish();
        call(delete("/api/v1/replies")).andExpect(status().isOk());

        // when
        reportPublisher.publish();
        reportPublisher.publish();

        // then
        then(reportWriter).should(times(1)).write(any());
        assertThat(needsRefresh()).isFalse();
        call(get(DECEMBER))
                .andExpect(jsonPath("$.data.counts.total").value(0))
                .andExpect(jsonPath("$.data.summary").isEmpty())
                .andExpect(jsonPath("$.data.improvement").isEmpty());
    }

    @Test
    @DisplayName("도착하기 전에 리뷰를 모두 지우면 발행하지 않는다")
    void allDeletedBeforeArrival() throws Exception {
        // given
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        willThrow(new IllegalStateException()).given(reportWriter).write(any());
        reportPublisher.publish();
        call(delete("/api/v1/replies")).andExpect(status().isOk());

        // when
        reportPublisher.publish();

        // then
        then(reportWriter).should(times(1)).write(any());
        expectNoArrival();
        assertThat(jdbc.sql("SELECT count(*) FROM monthly_report").query(Long.class).single())
                .isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-05T12:00:00+09:00", "2026-11-05T12:00:00+09:00"})
    @DisplayName("문구를 만드는 사이에 이달이나 지난달 답글이 지워지면 저장하지 않고 다시 만든다")
    void deletedWhileWriting(String createdAt) throws Exception {
        // given
        long deleted = add(createdAt, "라떼 향이 좋아요.", "PRAISE");
        long left = add("2026-12-06T12:00:00+09:00", "음료가 샜어요.", "COMPLAINT");
        willAnswer(
                        call -> {
                            call(delete("/api/v1/replies/" + deleted)).andExpect(status().isOk());
                            return draft("라떼 칭찬이 많았어요.");
                        })
                .given(reportWriter)
                .write(any());

        // when
        reportPublisher.publish();

        // then
        expectNoArrival();

        // when
        writes("음료 의견이 있었어요.");
        reportPublisher.publish();

        // then
        assertThat(lastMaterial().replyIds()).containsExactly(left);
        call(get(DECEMBER)).andExpect(jsonPath("$.data.summary").value("음료 의견이 있었어요."));
    }

    @Test
    @DisplayName("답글을 지우는 중이면 기다리지 않고 다음에 다시 만든다")
    void deletingWhileSaving() throws Exception {
        // given
        long deleting = add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        add("2026-12-06T12:00:00+09:00", "음료가 샜어요.", "COMPLAINT");

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            connection.createStatement().execute("DELETE FROM reply WHERE id = " + deleting);

            // when
            CompletableFuture.runAsync(reportPublisher::publish)
                    .orTimeout(10, TimeUnit.SECONDS)
                    .join();

            // then
            expectNoArrival();
            connection.rollback();
        }

        // when
        reportPublisher.publish();

        // then
        expectArrival("2027-01-01T00:05:00+09:00");
    }

    @Test
    @DisplayName("문구를 저장하는 중에 답글을 지우면 저장이 끝난 뒤에 지우고 문구를 비운다")
    void deleteWhileSaving() throws Exception {
        // given
        long replyId = add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        CompletableFuture<Void> deletion = new CompletableFuture<>();
        MonthlyReviewQueryService target = AopTestUtils.getTargetObject(monthlyReviewQueryService);
        willAnswer(
                        call -> {
                            Object kept = call.callRealMethod();
                            deletion.completeAsync(() -> deleteReply(replyId));
                            awaitBlocked();
                            return kept;
                        })
                .given(target)
                .keepAll(any());

        // when
        reportPublisher.publish();
        deletion.get(10, TimeUnit.SECONDS);

        // then
        assertThat(needsRefresh()).isTrue();
        call(get(DECEMBER))
                .andExpect(jsonPath("$.data.counts.total").value(0))
                .andExpect(jsonPath("$.data.summary").isEmpty());
    }

    @Test
    @DisplayName("다른 서버가 먼저 발행했으면 나중에 만든 문구는 버린다")
    void otherServer() throws Exception {
        // given
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        willAnswer(
                        call -> {
                            writes("먼저 만든 문구");
                            reportPublisher.publish();
                            setNow("2027-01-01T00:06:00+09:00");
                            return draft("나중에 만든 문구");
                        })
                .given(reportWriter)
                .write(any());

        // when
        reportPublisher.publish();

        // then
        call(get(DECEMBER)).andExpect(jsonPath("$.data.summary").value("먼저 만든 문구"));
        expectArrival("2027-01-01T00:05:00+09:00");
    }

    @Test
    @DisplayName("AI가 자료에 없는 답글이나 같은 분석값을 또 돌려주면 버린다")
    void strangeInsights() throws Exception {
        // given
        long mine = add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        long november = add("2026-11-05T12:00:00+09:00", "쿠키가 맛있어요.", "PRAISE");
        Insight insight = new Insight(mine, InsightType.MENU, "라떼", MenuSentiment.GOOD);
        writes(
                "라떼 칭찬이 많았어요.",
                insight,
                insight,
                new Insight(november, InsightType.REQUEST, "얼음 적게", null),
                new Insight(Long.MAX_VALUE, InsightType.REQUEST, "얼음 적게", null));

        // when
        reportPublisher.publish();

        // then
        call(get(DECEMBER)).andExpect(jsonPath("$.data.menuReactions[0].good").value(1));
        assertThat(jdbc.sql("SELECT reply_id FROM reply_insight").query(Long.class).list())
                .containsExactly(mine);
    }

    @Test
    @DisplayName("앱에 보낼 수 없는 문구와 분석값은 만들 수 없다")
    void invalidDraft() {
        String notice = "가".repeat(39) + "🍀";

        assertThat(draftWithNotice(notice).improvement().suggestedNotice()).isEqualTo(notice);
        assertThat(new ReportDraft("요약", null, List.of()).improvement()).isNull();
        assertThatIllegalArgumentException().isThrownBy(() -> draftWithNotice(notice + "가"));
        assertThatIllegalArgumentException().isThrownBy(() -> draftWithNotice(null));
        assertThatIllegalArgumentException().isThrownBy(() -> draft(" "));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Insight(1, InsightType.REQUEST, "가".repeat(51), null));
        assertThatIllegalArgumentException().isThrownBy(() -> new Insight(1, null, "얼음 적게", null));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Insight(1, InsightType.MENU, "라떼", null));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Insight(1, InsightType.REQUEST, "얼음 적게", MenuSentiment.GOOD));
    }

    @Test
    @DisplayName("AI 함수가 연결되지 않은 서버에서는 발행하지 않는다")
    @SuppressWarnings("unchecked")
    void noWriter() throws Exception {
        add("2026-12-05T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");

        new ReportPublisher(mock(ObjectProvider.class), null, null, null, clock).publish();

        expectNoArrival();
    }

    private static ReportDraft draft(String summary, Insight... insights) {
        return new ReportDraft(
                summary,
                new ReportImprovement("포장 의견이 늘었어요.", "음료가 샜다는 의견이 있었어요.", "뚜껑을 한 번 더 확인할게요."),
                List.of(insights));
    }

    private static ReportDraft draftWithNotice(String notice) {
        return new ReportDraft(
                "요약", new ReportImprovement("포장 의견이 늘었어요.", "근거", notice), List.of());
    }

    /** AI가 이제부터 이 문구를 만들게 한다. */
    private void writes(String summary, Insight... insights) {
        willReturn(draft(summary, insights)).given(reportWriter).write(any());
    }

    /** AI에 마지막으로 넘긴 자료 */
    private ReportMaterial lastMaterial() {
        ArgumentCaptor<ReportMaterial> captor = ArgumentCaptor.forClass(ReportMaterial.class);
        then(reportWriter).should(atLeastOnce()).write(captor.capture());
        return captor.getValue();
    }

    private void expectArrival(String time) throws Exception {
        call(get(REPORTS))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].yearMonth").value("2026-12"))
                .andExpect(jsonPath("$.data.items[0].publishedAt").value(time));
        call(get(NOTIFICATIONS))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].occurredAt").value(time));
    }

    private void expectNoArrival() throws Exception {
        call(get(REPORTS)).andExpect(jsonPath("$.data.items").isEmpty());
        call(get(NOTIFICATIONS)).andExpect(jsonPath("$.data.items").isEmpty());
    }

    private void expectData(ResultActions result, String data) throws Exception {
        result.andExpect(status().isOk())
                .andExpect(
                        content()
                                .json(
                                        """
                                        {"success":true,"code":"SUCCESS","message":"요청에 성공했습니다.",
                                         "data":%s}
                                        """
                                                .formatted(data),
                                        JsonCompareMode.STRICT));
    }

    private ResultActions call(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(
                request.with(jwt().jwt(jwt -> jwt.subject(String.valueOf(memberId)))));
    }

    private Void deleteReply(long replyId) {
        try {
            call(delete("/api/v1/replies/" + replyId)).andExpect(status().isOk());
            return null;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 다른 트랜잭션이 잠금을 기다릴 때까지 기다린다. */
    private void awaitBlocked() throws InterruptedException {
        Instant limit = Instant.now().plus(Duration.ofSeconds(10));
        while (jdbc.sql("SELECT count(*) FROM pg_locks WHERE NOT granted")
                        .query(Long.class)
                        .single()
                == 0) {
            assertThat(Instant.now()).isBefore(limit);
            Thread.sleep(20);
        }
    }

    private boolean needsRefresh() {
        return jdbc.sql("SELECT needs_refresh FROM monthly_report").query(Boolean.class).single();
    }

    private void setNow(String now) {
        given(clock.instant()).willReturn(OffsetDateTime.parse(now).toInstant());
    }

    private long createMember() {
        long id =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        jdbc.sql("INSERT INTO store (member_id) VALUES (?)").param(id).update();
        return id;
    }

    private long add(String createdAt, String review, String situation, String... causes) {
        long id =
                jdbc.sql(
                                """
                                INSERT INTO reply (store_id, request_key, review, content,
                                                   situation, created_at)
                                SELECT id, gen_random_uuid(), ?, '감사합니다.', ?, ?
                                FROM store WHERE member_id = ?
                                RETURNING id
                                """)
                        .params(review, situation, OffsetDateTime.parse(createdAt), memberId)
                        .query(Long.class)
                        .single();
        for (String cause : causes) {
            jdbc.sql("INSERT INTO reply_cause (reply_id, cause) VALUES (?, ?)")
                    .params(id, cause)
                    .update();
        }
        return id;
    }
}
