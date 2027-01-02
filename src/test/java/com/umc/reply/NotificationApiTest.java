package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.notification.entity.NotificationTarget;
import com.umc.reply.domain.notification.enums.NotificationType;
import com.umc.reply.domain.notification.service.command.NotificationCommandService;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class NotificationApiTest {

    private static final String URL = "/api/v1/notifications";

    @Autowired private NotificationCommandService notificationCommandService;
    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private TransactionTemplate transactionTemplate;
    @MockitoBean private Clock clock;

    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        setNow("2026-12-31T12:00:00+09:00");
        memberId = createMember();
    }

    @Test
    @DisplayName("로그인하지 않으면 알림을 볼 수 없다")
    void unauthorized() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("알림이 없으면 빈 목록을 받는다")
    void empty() throws Exception {
        list().andExpect(status().isOk())
                .andExpect(
                        content()
                                .json(
                                        """
                                        {"success":true,"code":"SUCCESS","message":"요청에 성공했습니다.",
                                         "data":{"items":[]}}
                                        """,
                                        JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("저장한 알림을 최신순으로 보고, 이동에 필요한 값만 target에서 받는다")
    void listItems() throws Exception {
        // given
        notificationCommandService.createNotification(
                memberId,
                NotificationType.MONTHLY_REPORT,
                "MONTHLY_REPORT:2026-11",
                "11월 리포트가 도착했어요",
                "한 달 동안 받은 칭찬과 아쉬운 점을 확인해 보세요",
                NotificationTarget.report(YearMonth.of(2026, 11)));
        create(NotificationType.NOTICE_EXPIRED, "notice", NotificationTarget.notice(12));
        create(NotificationType.FEEDBACK_ANSWER, "feedback", NotificationTarget.feedback(41));
        setNow("2026-12-31T12:00:01+09:00");
        create(NotificationType.CREDIT_EXHAUSTED, "exhausted", null);
        List<Long> ids = ids();

        // when & then
        list().andExpect(
                        content()
                                .json(
                                        """
                                        {"success":true,"code":"SUCCESS","message":"요청에 성공했습니다.",
                                         "data":{"items":[
                                          {"id":%d,"type":"CREDIT_EXHAUSTED","title":"제목","description":null,
                                           "occurredAt":"2026-12-31T12:00:01+09:00","readAt":null,"target":null},
                                          {"id":%d,"type":"FEEDBACK_ANSWER","title":"제목","description":null,
                                           "occurredAt":"2026-12-31T12:00:00+09:00","readAt":null,
                                           "target":{"feedbackId":41}},
                                          {"id":%d,"type":"NOTICE_EXPIRED","title":"제목","description":null,
                                           "occurredAt":"2026-12-31T12:00:00+09:00","readAt":null,
                                           "target":{"noticeId":12}},
                                          {"id":%d,"type":"MONTHLY_REPORT","title":"11월 리포트가 도착했어요",
                                           "description":"한 달 동안 받은 칭찬과 아쉬운 점을 확인해 보세요",
                                           "occurredAt":"2026-12-31T12:00:00+09:00","readAt":null,
                                           "target":{"yearMonth":"2026-11"}}
                                         ]}}
                                        """
                                                .formatted(
                                                        ids.get(3),
                                                        ids.get(2),
                                                        ids.get(1),
                                                        ids.get(0)),
                                        JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @EnumSource
    @DisplayName("모든 알림 종류를 저장할 수 있다")
    void everyType(NotificationType type) throws Exception {
        create(type, "key", null);

        list().andExpect(jsonPath("$.data.items[*].type", contains(type.name())));
    }

    @Test
    @DisplayName("같은 회원에게 같은 이벤트가 다시 오면 처음 알림만 남고, 다른 회원에게는 따로 남는다")
    void sameEvent() throws Exception {
        // given
        long otherId = createMember();

        // when
        create(NotificationType.CREDIT_LOW, "CREDIT_LOW:1", null);
        create(NotificationType.CREDIT_LOW, "CREDIT_LOW:1", null);
        create(NotificationType.CREDIT_LOW, "CREDIT_LOW:2", null);
        createFor(otherId, "CREDIT_LOW:1");

        // then
        assertThat(count(memberId)).isEqualTo(2);
        assertThat(count(otherId)).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 이벤트가 동시에 여러 번 와도 한 건만 저장하고 오류가 나지 않는다")
    void concurrentCreate() throws Exception {
        // given
        CountDownLatch start = new CountDownLatch(1);

        // when
        try (var executor = Executors.newFixedThreadPool(5)) {
            List<? extends Future<?>> results =
                    IntStream.range(0, 5)
                            .mapToObj(i ->
                                    executor.submit(() -> {
                                        start.await();
                                        createFor(memberId, "same");
                                        return null;
                                    }))
                            .toList();
            start.countDown();
            for (Future<?> result : results) {
                result.get();
            }
        }

        // then
        assertThat(count(memberId)).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 저장한 이벤트를 다시 불러도 부르는 쪽의 저장은 취소되지 않는다")
    void duplicateDoesNotBreakCaller() {
        // given
        createFor(memberId, "same");

        // when
        transactionTemplate.executeWithoutResult(status -> {
            createFor(memberId, "same");
            jdbc.sql("UPDATE member SET credit_alert = false WHERE id = ?")
                    .param(memberId)
                    .update();
        });

        // then
        assertThat(
                        jdbc.sql("SELECT credit_alert FROM member WHERE id = ?")
                                .param(memberId)
                                .query(Boolean.class)
                                .single())
                .isFalse();
    }

    @Test
    @DisplayName("부르는 쪽이 취소되면 알림도 남지 않는다")
    void rollbackWithCaller() {
        transactionTemplate.executeWithoutResult(status -> {
            createFor(memberId, "canceled");
            status.setRollbackOnly();
        });

        assertThat(count(memberId)).isZero();
    }

    @Test
    @DisplayName("없는 회원이면 저장하지 않고 넘어간다")
    void unknownMember() {
        createFor(Long.MAX_VALUE, "key");

        assertThat(count(Long.MAX_VALUE)).isZero();
    }

    @Test
    @DisplayName("1개월이 지난 알림은 목록과 모두 읽음에서 빠진다")
    void olderThanOneMonth() throws Exception {
        // given
        setNow("2026-11-30T11:59:59+09:00");
        create(NotificationType.AD_REWARD, "old", null);
        setNow("2026-11-30T12:00:00+09:00");
        create(NotificationType.MONTHLY_REFILL, "visible", null);

        // when & then
        setNow("2026-12-30T12:00:00+09:00");
        list().andExpect(jsonPath("$.data.items[*].type", contains("MONTHLY_REFILL")));
        send(patch(URL + "/read-all")).andExpect(jsonPath("$.data.readCount").value(1));
        assertThat(
                        jdbc.sql(
                                        "SELECT read_at IS NULL FROM notification WHERE dedup_key = 'old' AND member_id = ?")
                                .param(memberId)
                                .query(Boolean.class)
                                .single())
                .isTrue();
    }

    @Test
    @DisplayName("다시 읽어도 처음 읽은 시각을 받고, 목록에도 같은 시각이 보인다")
    void read() throws Exception {
        // given
        create(NotificationType.SERVICE_NOTICE, "key", null);
        long id = ids().getFirst();
        String first = "2026-12-31T12:00:00.123456+09:00";

        // when
        setNow("2026-12-31T12:00:00.123456789+09:00");
        ResultActions firstRead = send(patch(URL + "/" + id + "/read"));
        setNow("2026-12-31T13:00:00+09:00");
        ResultActions secondRead = send(patch(URL + "/" + id + "/read"));

        // then
        firstRead.andExpect(status().isOk()).andExpect(jsonPath("$.data.readAt").value(first));
        secondRead.andExpect(status().isOk()).andExpect(jsonPath("$.data.readAt").value(first));
        list().andExpect(jsonPath("$.data.items[0].readAt").value(first));
    }

    @Test
    @DisplayName("모두 읽음은 안 읽은 알림만 처리하고 전에 읽은 시각은 그대로 둔다")
    void readAll() throws Exception {
        // given
        create(NotificationType.CREDIT_LOW, "a", null);
        create(NotificationType.CREDIT_LOW, "b", null);
        create(NotificationType.CREDIT_LOW, "c", null);
        createFor(createMember(), "other");
        send(patch(URL + "/" + ids().getFirst() + "/read"));

        // when
        setNow("2026-12-31T13:00:00+09:00");
        ResultActions first = send(patch(URL + "/read-all"));
        ResultActions second = send(patch(URL + "/read-all"));

        // then
        first.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.readCount").value(2))
                .andExpect(jsonPath("$.data.readAt").value("2026-12-31T13:00:00+09:00"));
        second.andExpect(jsonPath("$.data.readCount").value(0));
        list().andExpect(
                        jsonPath(
                                "$.data.items[*].readAt",
                                contains(
                                        "2026-12-31T13:00:00+09:00",
                                        "2026-12-31T13:00:00+09:00",
                                        "2026-12-31T12:00:00+09:00")));
        assertThat(
                        jdbc.sql(
                                        "SELECT count(*) FROM notification WHERE dedup_key = 'other' AND read_at IS NOT NULL")
                                .query(Long.class)
                                .single())
                .isZero();
    }

    @Test
    @DisplayName("지운 알림은 목록에서 빠지고, 같은 이벤트가 다시 와도 생기지 않는다")
    void deleteNotification() throws Exception {
        // given
        create(NotificationType.CREDIT_LOW, "deleted", null);
        create(NotificationType.CREDIT_LOW, "kept", null);
        long id = ids().getFirst();

        // when
        send(delete(URL + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data").isEmpty());
        create(NotificationType.CREDIT_LOW, "deleted", null);

        // then
        list().andExpect(jsonPath("$.data.items", hasSize(1)));
        send(patch(URL + "/read-all")).andExpect(jsonPath("$.data.readCount").value(1));
        expectNotFound(send(delete(URL + "/" + id)));
        expectNotFound(send(patch(URL + "/" + id + "/read")));
    }

    @Test
    @DisplayName("남의 알림과 없는 알림은 똑같이 404로 답한다")
    void notMine() throws Exception {
        // given
        long otherId = createMember();
        createFor(otherId, "other");
        long id = idsOf(otherId).getFirst();

        // when & then
        for (long notificationId : List.of(id, Long.MAX_VALUE)) {
            expectNotFound(send(patch(URL + "/" + notificationId + "/read")));
            expectNotFound(send(delete(URL + "/" + notificationId)));
        }
        assertThat(count(otherId)).isEqualTo(1);
    }

    @Test
    @DisplayName("알림 번호가 양수가 아니면 400 응답을 받는다")
    void invalidId() throws Exception {
        for (String id : List.of("0", "-1", "abc")) {
            for (MockHttpServletRequestBuilder request :
                    List.of(patch(URL + "/" + id + "/read"), delete(URL + "/" + id))) {
                send(request)
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
            }
        }
    }

    private long createMember() {
        return jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                .query(Long.class)
                .single();
    }

    private void setNow(String now) {
        given(clock.instant()).willReturn(Instant.from(OffsetDateTime.parse(now)));
    }

    private void create(NotificationType type, String dedupKey, NotificationTarget target) {
        notificationCommandService.createNotification(memberId, type, dedupKey, "제목", null, target);
    }

    private void createFor(long memberId, String dedupKey) {
        notificationCommandService.createNotification(
                memberId, NotificationType.CREDIT_LOW, dedupKey, "제목", null, null);
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(
                request.with(jwt().jwt(token -> token.subject(String.valueOf(memberId)))));
    }

    private ResultActions list() throws Exception {
        return send(get(URL));
    }

    private List<Long> ids() {
        return idsOf(memberId);
    }

    private List<Long> idsOf(long memberId) {
        return jdbc.sql("SELECT id FROM notification WHERE member_id = ? ORDER BY id")
                .param(memberId)
                .query(Long.class)
                .list();
    }

    private long count(long memberId) {
        return idsOf(memberId).size();
    }

    private static void expectNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));
    }
}
