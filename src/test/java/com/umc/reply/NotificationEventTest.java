package com.umc.reply;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;

import com.umc.reply.domain.notification.enums.NotificationType;
import com.umc.reply.domain.notification.service.command.NotificationCommandService;
import com.umc.reply.domain.store.service.command.NoticeExpiryNotifier;
import com.umc.reply.domain.usage.service.command.UsageCommandService;
import com.umc.reply.domain.usage.service.command.UsageNotifier;
import com.umc.reply.domain.usage.service.query.UsageQueryService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class NotificationEventTest {

    @Autowired private UsageCommandService usageCommandService;
    @Autowired private UsageQueryService usageQueryService;
    @Autowired private UsageNotifier usageNotifier;
    @Autowired private NoticeExpiryNotifier noticeExpiryNotifier;
    @Autowired private ThreadPoolTaskExecutor applicationTaskExecutor;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcClient jdbc;
    @MockitoSpyBean private NotificationCommandService notificationCommandService;
    @MockitoBean private Clock clock;

    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        setNow("2026-12-30T12:00:00+09:00");
        memberId = createMember("2026-12-01T00:00:00+09:00");
    }

    @Test
    @DisplayName("광고 보상은 저장한 보상마다 한 번 알리고, 같은 거래 번호는 다시 알리지 않는다")
    void adReward() {
        // when
        usageCommandService.rewardAd(memberId, "tx-" + memberId);
        usageCommandService.rewardAd(memberId, "tx-" + memberId);

        // then
        long rewardId =
                jdbc.sql("SELECT id FROM ad_reward WHERE transaction_id = ?")
                        .param("tx-" + memberId)
                        .query(Long.class)
                        .single();
        assertThat(keys()).containsExactly("AD_REWARD:" + rewardId);
        assertThat(texts()).containsExactly("AI 답글 5회를 받았어요 / 광고 보상이 들어왔어요. 지금 남은 답글은 35회예요");
    }

    @Test
    @DisplayName("3회가 된 생성과 0회가 된 생성에서만 한 번씩 알린다")
    void lowAndExhausted() {
        // given
        remaining(5);

        // when
        long[] ids = LongStream.range(0, 5).map(i -> use()).toArray();
        usageCommandService.confirm(ids[1]);

        // then
        assertThat(keys())
                .containsExactlyInAnyOrder("CREDIT_LOW:" + ids[1], "CREDIT_EXHAUSTED:" + ids[4]);
        assertThat(texts())
                .containsExactlyInAnyOrder(
                        "AI 답글이 3회 남았어요 / 홈에서 남은 AI 답글 횟수를 확인해 보세요",
                        "AI 답글을 모두 사용했어요 / 남은 AI 답글은 0회예요");
    }

    @Test
    @DisplayName("예약만 했거나 실패해서 돌려준 생성은 알리지 않고, 기준을 지난 확정에서만 알린다")
    void reservedOnly() {
        // given
        remaining(4);
        long failed = reserve();
        long low = reserve();
        long second = reserve();
        long third = reserve();
        assertThat(keys()).isEmpty();

        // when
        usageCommandService.confirm(low);
        usageCommandService.confirm(second);
        usageCommandService.cancel(failed);
        usageCommandService.confirm(third);

        // then
        assertThat(keys()).containsExactly("CREDIT_LOW:" + low);
        long last = use();
        assertThat(keys()).containsExactly("CREDIT_LOW:" + low, "CREDIT_EXHAUSTED:" + last);
    }

    @Test
    @DisplayName("광고로 충전한 뒤 다시 3회가 되면 같은 달에도 또 알린다")
    void lowAgain() {
        // given
        remaining(4);
        long first = use();
        usageCommandService.rewardAd(memberId, "tx-" + memberId);

        // when
        long[] ids = LongStream.range(0, 5).map(i -> use()).toArray();

        // then
        assertThat(keys())
                .filteredOn(key -> key.startsWith("CREDIT"))
                .containsExactlyInAnyOrder("CREDIT_LOW:" + first, "CREDIT_LOW:" + ids[4]);
    }

    @Test
    @DisplayName("지난달에 잡은 횟수를 이번 달에 확정하면 알리지 않는다")
    void lastMonth() {
        // given
        remaining(4);
        long id = reserve();

        // when
        setNow("2027-01-01T00:00:00+09:00");
        usageCommandService.confirm(id);

        // then
        assertThat(keys()).isEmpty();
    }

    @Test
    @DisplayName("알림 저장이 실패해도 횟수와 보상은 그대로 저장한다")
    void notificationFailure() {
        // given
        willThrow(new IllegalStateException("알림 오류"))
                .given(notificationCommandService)
                .createNotification(anyLong(), any(), anyString(), any(), any(), any());
        remaining(4);

        // when
        use();
        boolean rewarded = usageCommandService.rewardAd(memberId, "tx-" + memberId);

        // then
        assertThat(rewarded).isTrue();
        assertThat(keys()).isEmpty();
        assertThat(usageQueryService.getMyUsage(memberId).usedCount()).isEqualTo(27);
        assertThat(usageQueryService.getMyUsage(memberId).adCount()).isEqualTo(5);
    }

    @Test
    @DisplayName("확정이나 보상이 취소되면 알림도 남지 않는다")
    void rollback() {
        // given
        remaining(4);
        long id = reserve();

        // when
        transactionTemplate.executeWithoutResult(status -> {
            usageCommandService.confirm(id);
            usageCommandService.rewardAd(memberId, "tx-" + memberId);
            status.setRollbackOnly();
        });

        // then
        assertThat(keys()).isEmpty();
    }

    @Test
    @DisplayName("매월 충전은 그달 전에 가입한 회원에게 한 번만 알리고, 한 명이 실패해도 나머지는 알린다")
    void monthlyRefill() {
        // given
        long failed = memberId;
        memberId = createMember("2026-12-31T23:59:59+09:00");
        long joinedThisMonth = createMember("2027-01-01T00:00:00+09:00");
        willThrow(new IllegalStateException("알림 오류"))
                .given(notificationCommandService)
                .createNotification(
                        eq(failed),
                        eq(NotificationType.MONTHLY_REFILL),
                        any(),
                        any(),
                        any(),
                        any());

        // when
        setNow("2027-01-01T00:01:00+09:00");
        usageNotifier.notifyMonthlyRefill();
        usageNotifier.notifyMonthlyRefill();

        // then
        assertThat(keys()).containsExactly("MONTHLY_REFILL:2027-01");
        assertThat(texts()).containsExactly("1월 AI 답글 30회가 채워졌어요 / 매월 1일 0시에 다시 채워져요");
        assertThat(keysOf(failed)).isEmpty();
        assertThat(keysOf(joinedThisMonth)).isEmpty();
    }

    @Test
    @DisplayName("어제 끝난 공지만 한 번 알리고, 기간을 늘렸다가 다시 끝나면 또 알린다")
    void noticeExpired() {
        // given
        long storeId = createStore();
        long expired = notice(storeId, "쿠키를 드려요.", "2026-12-29");
        notice(storeId, "오늘까지", "2026-12-30");
        notice(storeId, "그제 끝남", "2026-12-28");
        notice(storeId, "고정", null);

        // when
        noticeExpiryNotifier.notifyExpired();
        noticeExpiryNotifier.notifyExpired();

        // then
        assertThat(keys()).containsExactly("NOTICE_EXPIRED:" + expired + ":2026-12-29");
        assertThat(texts()).containsExactly("공지 기간이 끝났어요 / ‘쿠키를 드려요.’ 공지를 답글에서 뺐어요");
        assertThat(
                        jdbc.sql("SELECT target->>'noticeId' FROM notification WHERE member_id = ?")
                                .param(memberId)
                                .query(Long.class)
                                .single())
                .isEqualTo(expired);

        jdbc.sql("UPDATE store_notice SET end_date = '2027-01-05' WHERE id = ?")
                .param(expired)
                .update();
        setNow("2027-01-06T00:01:00+09:00");
        noticeExpiryNotifier.notifyExpired();
        assertThat(keys())
                .containsExactly(
                        "NOTICE_EXPIRED:" + expired + ":2026-12-29",
                        "NOTICE_EXPIRED:" + expired + ":2027-01-05");
    }

    @Test
    @DisplayName("답글에 공지를 넣지 않는 가게에는 공지 종료를 알리지 않는다")
    void noticeDisabled() {
        long storeId = createStore();
        notice(storeId, "공지", "2026-12-29");
        jdbc.sql("UPDATE store SET notice_enabled = false WHERE id = ?").param(storeId).update();
        noticeExpiryNotifier.notifyExpired();
        assertThat(keys()).isEmpty();
    }

    private List<String> keys() {
        return keysOf(memberId);
    }

    private List<String> keysOf(long id) {
        return read("dedup_key", id);
    }

    private List<String> texts() {
        return read("title || ' / ' || description", memberId);
    }

    private List<String> read(String column, long id) {
        awaitNotifications();
        return jdbc.sql("SELECT " + column + " FROM notification WHERE member_id = ? ORDER BY id")
                .param(id)
                .query(String.class)
                .list();
    }

    /** 먼저 맡긴 알림 저장이 끝나야 모든 스레드가 모인다. */
    private void awaitNotifications() {
        int threads = applicationTaskExecutor.getCorePoolSize();
        CyclicBarrier allIdle = new CyclicBarrier(threads);
        IntStream.range(0, threads)
                .mapToObj(i -> applicationTaskExecutor.submit(() -> allIdle.await(5, SECONDS)))
                .toList()
                .forEach(task -> {
                    try {
                        task.get();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
    }

    private void remaining(int count) {
        usageQueryService.getMyUsage(memberId);
        usageCommandService.carryOver(memberId, YearMonth.now(clock), 30 - count, 0);
    }

    private long use() {
        long id = reserve();
        usageCommandService.confirm(id);
        return id;
    }

    private long reserve() {
        long id =
                jdbc.sql(
                                """
                                INSERT INTO generation (member_id, request_key, type, status, input_hash)
                                VALUES (?, ?, 'REVIEW', 'REQUESTED', ?) RETURNING id
                                """)
                        .params(memberId, UUID.randomUUID(), UUID.randomUUID().toString())
                        .query(Long.class)
                        .single();
        usageCommandService.reserve(memberId, id);
        return id;
    }

    private long createMember(String createdAt) {
        return jdbc.sql("INSERT INTO member (created_at) VALUES (?) RETURNING id")
                .param(OffsetDateTime.parse(createdAt))
                .query(Long.class)
                .single();
    }

    private long createStore() {
        return jdbc.sql("INSERT INTO store (member_id) VALUES (?) RETURNING id")
                .param(memberId)
                .query(Long.class)
                .single();
    }

    private long notice(long storeId, String content, String endDate) {
        LocalDate date = endDate == null ? null : LocalDate.parse(endDate);
        return jdbc.sql(
                        """
                        INSERT INTO store_notice
                            (store_id, content, insertion, pinned, start_date, end_date, sort_order)
                        VALUES (?, ?, 'WHEN_RELATED', ?, ?::date, ?::date, 1) RETURNING id
                        """)
                .params(
                        storeId,
                        content,
                        date == null,
                        endDate == null ? null : "2026-12-01",
                        endDate)
                .query(Long.class)
                .single();
    }

    private void setNow(String now) {
        given(clock.instant()).willReturn(Instant.from(OffsetDateTime.parse(now)));
    }
}
