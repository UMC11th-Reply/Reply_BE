package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.usage.dto.response.UsageResponse;
import com.umc.reply.domain.usage.service.command.UsageCommandService;
import com.umc.reply.domain.usage.service.query.UsageQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.external.ad.AdMobReward;
import com.umc.reply.global.external.ad.AdMobVerifier;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.LongConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "reply.admob.ad-unit-ids=123,456")
@AutoConfigureMockMvc
class UsageCommandTest {

    private static final String CALLBACK = "/api/v1/ads/rewards/callback?any=query";

    @Autowired private UsageCommandService usageCommandService;
    @Autowired private UsageQueryService usageQueryService;
    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private TransactionTemplate transactionTemplate;
    @MockitoBean private AdMobVerifier adMobVerifier;
    @MockitoBean private Clock clock;

    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        setNow("2026-12-30T12:00:00+09:00");
        memberId = createMember();
        jdbc.sql("DELETE FROM daily_reply_count").update();
    }

    @Test
    @DisplayName("예약하면 바로 1회가 줄고, 확정해도 그대로다")
    void reserveAndConfirm() {
        // given
        long generationId = generation("리뷰");

        // when & then
        usageCommandService.reserve(memberId, generationId);
        assertThat(usage().usedCount()).isEqualTo(1);
        assertThat(dailyReplyCount("2026-12-30")).isZero();

        usageCommandService.confirm(generationId);
        assertThat(usage().usedCount()).isEqualTo(1);
        assertThat(usage().dailyCounts()).hasSize(1);
        assertThat(dailyReplyCount("2026-12-30")).isEqualTo(1);
    }

    @Test
    @DisplayName("예약, 확정, 반환을 두 번씩 불러도 한 번만 처리한다")
    void repeated() {
        // given
        long confirmed = generation("리뷰1");
        long canceled = generation("리뷰2");

        // when
        for (int i = 0; i < 2; i++) {
            usageCommandService.reserve(memberId, confirmed);
        }
        for (int i = 0; i < 2; i++) {
            usageCommandService.confirm(confirmed);
        }
        usageCommandService.reserve(memberId, canceled);
        for (int i = 0; i < 2; i++) {
            usageCommandService.cancel(canceled);
        }

        // then
        assertThat(usage().usedCount()).isEqualTo(1);
        assertThat(dailyReplyCount("2026-12-30")).isEqualTo(1);
    }

    @Test
    @DisplayName("돌려준 뒤 늦게 온 성공은 차감하지 않고, 확정한 뒤의 반환은 무시한다")
    void lateResult() {
        // given
        long timedOut = generation("리뷰1");
        long succeeded = generation("리뷰2");
        usageCommandService.reserve(memberId, timedOut);
        usageCommandService.reserve(memberId, succeeded);

        // when
        usageCommandService.cancel(timedOut);
        usageCommandService.confirm(timedOut);
        usageCommandService.confirm(succeeded);
        usageCommandService.cancel(succeeded);

        // then
        assertThat(usage().usedCount()).isEqualTo(1);
        assertThat(dailyReplyCount("2026-12-30")).isEqualTo(1);
    }

    @Test
    @DisplayName("실패해서 돌려준 생성을 다시 시도하면 다시 1회를 잡는다")
    void retryAfterCancel() {
        // given
        long generationId = generation("리뷰");
        usageCommandService.reserve(memberId, generationId);
        usageCommandService.cancel(generationId);

        // when
        usageCommandService.reserve(memberId, generationId);
        usageCommandService.confirm(generationId);

        // then
        assertThat(usage().usedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 차감한 리뷰로 다시 만들면 남은 횟수가 없어도 차감 없이 된다")
    void sameReview() {
        // given
        use("리뷰");
        setUsedCount(30);
        long again = generation("리뷰");

        // when
        usageCommandService.reserve(memberId, again);
        usageCommandService.confirm(again);

        // then
        assertThat(usage().usedCount()).isEqualTo(30);
        assertThat(dailyReplyCount("2026-12-30")).isEqualTo(1);
    }

    @Test
    @DisplayName("실패한 리뷰나 다른 회원이 쓴 같은 리뷰는 차감한 것으로 보지 않는다")
    void sameReviewNotCharged() {
        // given
        long failed = generation("리뷰");
        usageCommandService.reserve(memberId, failed);
        usageCommandService.cancel(failed);
        use("리뷰");
        assertThat(usage().usedCount()).isEqualTo(1);

        // when
        memberId = createMember();
        use("리뷰");

        // then
        assertThat(usage().usedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 리뷰 두 개를 함께 만들어 둘 다 성공하면 1회만 차감한다")
    void sameReviewTogether() {
        // given
        long first = generation("리뷰");
        long second = generation("리뷰");
        usageCommandService.reserve(memberId, first);
        usageCommandService.reserve(memberId, second);

        // when
        usageCommandService.confirm(first);
        usageCommandService.confirm(second);

        // then
        assertThat(usage().usedCount()).isEqualTo(1);
        assertThat(dailyReplyCount("2026-12-30")).isEqualTo(1);
    }

    @Test
    @DisplayName("남은 횟수가 없으면 409 오류를 내고 아무것도 남기지 않는다")
    void limit() {
        // given
        usage();
        setUsedCount(29);
        use("마지막");
        long over = generation("초과");

        // when & then
        assertThatThrownBy(() -> usageCommandService.reserve(memberId, over))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode().getCode())
                                        .isEqualTo("USAGE_LIMIT_EXCEEDED"));
        assertThat(usage().remainingCount()).isZero();
        assertThat(usage().dailyCounts()).extracting("count").containsExactly(1);
    }

    @Test
    @DisplayName("1회 남았을 때 동시에 예약하면 하나만 된다")
    void concurrentReserve() throws Exception {
        // given
        usage();
        setUsedCount(29);

        // when
        int succeeded =
                runTogether(
                        List.of(generation("가"), generation("나"), generation("다")),
                        id -> usageCommandService.reserve(memberId, id));

        // then
        assertThat(succeeded).isEqualTo(1);
        assertThat(usage().usedCount()).isEqualTo(30);
    }

    @Test
    @DisplayName("확정과 반환이 동시에 와도 한쪽만 처리한다")
    void concurrentFinish() throws Exception {
        // given
        long id = generation("리뷰");
        usageCommandService.reserve(memberId, id);

        // when
        runTogether(
                List.of(1L, 2L, 3L, 4L),
                i -> {
                    if (i % 2 == 0) {
                        usageCommandService.confirm(id);
                    } else {
                        usageCommandService.cancel(id);
                    }
                });

        // then
        assertThat(usage().usedCount()).isEqualTo(dailyReplyCount("2026-12-30")).isIn(0, 1);
    }

    @Test
    @DisplayName("달이 바뀐 뒤 끝난 생성은 횟수를 잡은 달에 돌려준다")
    void monthBoundary() {
        // given
        setNow("2026-12-31T23:59:59+09:00");
        long id = generation("리뷰");
        usageCommandService.reserve(memberId, id);

        // when
        setNow("2027-01-01T00:00:00+09:00");
        usageCommandService.cancel(id);

        // then
        assertThat(usage().usedCount()).isZero();
        setNow("2026-12-31T23:59:59+09:00");
        assertThat(usage().usedCount()).isZero();
    }

    @Test
    @DisplayName("반환이 늦어진 사이 다음 달에 다시 예약하면 두 달의 횟수를 모두 그대로 둔다")
    void lateCancelAfterNextMonthReserve() throws Exception {
        // given
        use("다른 리뷰");
        long id = generation("리뷰");
        usageCommandService.reserve(memberId, id);
        usageCommandService.cancel(id);

        try (var executor = Executors.newSingleThreadExecutor()) {
            // when: 12월 줄을 잠가 두 번째 반환을 기다리게 하고, 그 사이 1월에 다시 예약한다
            Future<?> lateCancel =
                    transactionTemplate.execute(status -> {
                        jdbc.sql("SELECT id FROM monthly_usage WHERE member_id = ? FOR UPDATE")
                                .param(memberId)
                                .query(Long.class)
                                .single();
                        Future<?> waiting = executor.submit(() -> usageCommandService.cancel(id));
                        awaitLockWait();
                        setNow("2027-01-01T00:00:00+09:00");
                        runInOtherThread(() -> usageCommandService.reserve(memberId, id));
                        return waiting;
                    });
            lateCancel.get();
        }

        // then
        assertThat(usage().usedCount()).isEqualTo(1);
        assertThat(usage().dailyCounts()).hasSize(1);
        setNow("2026-12-30T12:00:00+09:00");
        assertThat(usage().usedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("다시 가입한 회원은 전에 쓴 횟수와 광고로 받은 횟수를 이어받는다")
    void carryOver() {
        // when
        usageCommandService.carryOver(memberId, YearMonth.of(2026, 12), 33, 5);

        // then
        assertThat(usage().remainingCount()).isEqualTo(2);
        assertThat(usage().dailyCounts()).isEmpty();
    }

    @Test
    @DisplayName("같은 거래 번호의 광고 보상은 여러 번 와도 5회만 더하고 본문 없이 200으로 답한다")
    void adReward() throws Exception {
        // given
        givenReward("123", String.valueOf(memberId));

        // when & then
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get(CALLBACK))
                    .andExpect(status().isOk())
                    .andExpect(content().string(""));
        }
        assertThat(usage().adCount()).isEqualTo(5);
        assertThat(usage().remainingCount()).isEqualTo(35);
    }

    @Test
    @DisplayName("같은 광고 보상이 동시에 와도 5회만 더한다")
    void concurrentAdReward() throws Exception {
        String transactionId = UUID.randomUUID().toString();
        int succeeded =
                runTogether(
                        List.of(1L, 2L, 3L, 4L),
                        i -> usageCommandService.rewardAd(memberId, transactionId));
        assertThat(succeeded).isEqualTo(4);
        assertThat(usage().adCount()).isEqualTo(5);
    }

    @ParameterizedTest
    @DisplayName("우리 광고가 아니거나 회원을 알 수 없으면 보상 없이 200으로 답한다")
    @CsvSource({"999,", "123,", "123,abc", "123,0", "123,999999999"})
    void adRewardIgnored(String adUnit, String userId) throws Exception {
        // given
        givenReward(adUnit, adUnit.equals("999") ? String.valueOf(memberId) : userId);
        long before = countAdRewards();

        // when & then
        mockMvc.perform(get(CALLBACK)).andExpect(status().isOk());
        assertThat(countAdRewards()).isEqualTo(before);
        assertThat(usage().adCount()).isZero();
    }

    @Test
    @DisplayName("광고사 서명이 틀리면 400 응답을 받는다")
    void adSignatureInvalid() throws Exception {
        given(adMobVerifier.verify(any())).willReturn(Optional.empty());
        mockMvc.perform(get(CALLBACK))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AD_SIGNATURE_INVALID"));
    }

    private void givenReward(String adUnit, String userId) {
        given(adMobVerifier.verify("any=query"))
                .willReturn(
                        Optional.of(new AdMobReward(adUnit, UUID.randomUUID().toString(), userId)));
    }

    /** 함께 시작해서 오류 없이 끝난 개수를 돌려준다. */
    private int runTogether(List<Long> values, LongConsumer action) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        int succeeded = 0;
        try (var executor = Executors.newFixedThreadPool(values.size())) {
            List<Future<Boolean>> results =
                    values.stream()
                            .map(value ->
                                    executor.submit(() -> {
                                        start.await();
                                        try {
                                            action.accept(value);
                                            return true;
                                        } catch (BusinessException e) {
                                            return false;
                                        }
                                    }))
                            .toList();
            start.countDown();
            for (Future<Boolean> result : results) {
                succeeded += result.get() ? 1 : 0;
            }
        }
        return succeeded;
    }

    private void awaitLockWait() {
        String waiting = "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'";
        await().atMost(Duration.ofSeconds(5))
                .until(() -> jdbc.sql(waiting).query(Long.class).single() > 0);
    }

    private static void runInOtherThread(Runnable action) {
        CompletableFuture.runAsync(action).join();
    }

    private void use(String review) {
        long id = generation(review);
        usageCommandService.reserve(memberId, id);
        usageCommandService.confirm(id);
    }

    private UsageResponse usage() {
        return usageQueryService.getMyUsage(memberId);
    }

    private void setNow(String now) {
        given(clock.instant()).willReturn(Instant.from(OffsetDateTime.parse(now)));
    }

    private void setUsedCount(int usedCount) {
        jdbc.sql("UPDATE monthly_usage SET used_count = ? WHERE member_id = ?")
                .params(usedCount, memberId)
                .update();
    }

    private long createMember() {
        return jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                .query(Long.class)
                .single();
    }

    private long generation(String review) {
        return jdbc.sql(
                        """
                        INSERT INTO generation (member_id, request_key, type, status, input_hash)
                        VALUES (?, ?, 'REVIEW', 'REQUESTED', ?) RETURNING id
                        """)
                .params(memberId, UUID.randomUUID(), review)
                .query(Long.class)
                .single();
    }

    private int dailyReplyCount(String date) {
        return jdbc.sql("SELECT reply_count FROM daily_reply_count WHERE reply_date = ?::date")
                .param(date)
                .query(Integer.class)
                .optional()
                .orElse(0);
    }

    private long countAdRewards() {
        return jdbc.sql("SELECT count(*) FROM ad_reward").query(Long.class).single();
    }
}
