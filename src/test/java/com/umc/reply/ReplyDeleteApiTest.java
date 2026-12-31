package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.report.service.command.ReportCommandService;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReplyDeleteApiTest {

    private static final String URL = "/api/v1/replies";

    /** 문구 | 고쳐볼 점 | 다시 만들기. 도착 시각과 읽은 시각은 그대로여야 한다. */
    private static final String UNCHANGED = "요약|{\"cause\": \"PACKAGING\"}|false|true";

    private static final String REFRESHING = "null|null|true|true";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @MockitoBean private Clock clock;
    @MockitoSpyBean private ReportCommandService reportCommandService;

    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.instant()).willReturn(Instant.parse("2026-12-28T06:00:00Z"));
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        memberId = createMember();
    }

    @Test
    @DisplayName("로그인하지 않으면 답글을 지울 수 없다")
    void unauthorized() throws Exception {
        for (String url : List.of(URL, URL + "/1")) {
            mockMvc.perform(delete(url))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        }
    }

    @Test
    @DisplayName("답글 하나를 원인, 분석값과 함께 지우고, 다시 지우면 404 응답을 받는다")
    void deleteOne() throws Exception {
        // given
        long id = add("2026-12-28T14:00:00+09:00");
        long other = add("2026-12-28T14:00:00+09:00");

        // when & then
        expectData(remove("/" + id), "null");
        assertThat(replyIds()).containsExactly(other);
        assertThat(detailCount(id)).isZero();
        assertThat(detailCount(other)).isEqualTo(2);
        expectNotFound(remove("/" + id));
    }

    @Test
    @DisplayName("없는 답글과 다른 가게의 답글은 똑같이 404 응답을 받고 지워지지 않는다")
    void deleteOthers() throws Exception {
        // given
        long me = memberId;
        memberId = createMember();
        long others = add("2026-12-28T14:00:00+09:00");
        addReport("2026-12");
        long owner = memberId;
        memberId = me;

        // when
        expectNotFound(remove("/" + others));
        expectNotFound(remove("/" + Long.MAX_VALUE));
        expectData(remove(""), "{\"deletedCount\":0}");

        // then
        memberId = owner;
        assertThat(replyIds()).containsExactly(others);
        assertThat(report("2026-12")).isEqualTo(UNCHANGED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/0", "/-1", "/a"})
    @DisplayName("답글 번호가 올바르지 않으면 400 응답을 받는다")
    void invalidId(String path) throws Exception {
        remove(path)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @Test
    @DisplayName("답글 하나를 지우면 한국 시간으로 그 달과 다음 달 리포트만 다시 만들게 한다")
    void refreshReports() throws Exception {
        // given: 세계 표준시로는 아직 10월인 답글
        long id = add("2026-11-01T00:00:00+09:00");
        for (String yearMonth : List.of("2026-10", "2026-11", "2026-12", "2027-01")) {
            addReport(yearMonth);
        }

        // when
        remove("/" + id).andExpect(status().isOk());

        // then
        assertThat(report("2026-10")).isEqualTo(UNCHANGED);
        assertThat(report("2026-11")).isEqualTo(REFRESHING);
        assertThat(report("2026-12")).isEqualTo(REFRESHING);
        assertThat(report("2027-01")).isEqualTo(UNCHANGED);
    }

    @Test
    @DisplayName("기간 없이 전체 삭제하면 검색어와 필터를 보내도 모두 지우고, 다시 지우면 0건이다")
    void deleteAll() throws Exception {
        // given
        add("2025-12-31T23:59:59.999999+09:00");
        add("2026-10-15T00:00:00+09:00");
        add("2026-10-16T00:00:00+09:00");
        for (String yearMonth :
                List.of("2025-12", "2026-01", "2026-02", "2026-09", "2026-10", "2026-11")) {
            addReport(yearMonth);
        }

        // when & then
        expectData(remove("?keyword=없는말&filters=PRAISE"), "{\"deletedCount\":3}");
        assertThat(replyIds()).isEmpty();
        assertThat(report("2025-12")).isEqualTo(REFRESHING);
        assertThat(report("2026-01")).isEqualTo(REFRESHING);
        assertThat(report("2026-02")).isEqualTo(UNCHANGED);
        assertThat(report("2026-09")).isEqualTo(UNCHANGED);
        assertThat(report("2026-10")).isEqualTo(REFRESHING);
        assertThat(report("2026-11")).isEqualTo(REFRESHING);
        expectData(remove(""), "{\"deletedCount\":0}");
    }

    @Test
    @DisplayName("기간을 보내면 종료일 당일까지 그 기간의 답글만 지운다")
    void deletePeriod() throws Exception {
        // given
        long before = add("2026-10-31T23:59:59.999999+09:00");
        add("2026-11-01T00:00:00+09:00");
        add("2026-11-02T23:59:59.999999+09:00");
        long after = add("2026-11-03T00:00:00+09:00");
        addReport("2026-10");
        addReport("2026-11");

        // when & then
        expectData(remove("?startDate=2026-11-01&endDate=2026-11-02"), "{\"deletedCount\":2}");
        assertThat(replyIds()).containsExactly(before, after);
        assertThat(report("2026-10")).isEqualTo(UNCHANGED);
        assertThat(report("2026-11")).isEqualTo(REFRESHING);
    }

    @ParameterizedTest
    @DisplayName("기간이 올바르지 않으면 틀린 값을 알려 주고 아무것도 지우지 않는다")
    @CsvSource({
        "?startDate=2026-12-01, endDate, 시작일과 종료일을 함께 보내 주세요.",
        "?endDate=2026-12-28, startDate, 시작일과 종료일을 함께 보내 주세요.",
        "?startDate=&endDate=, startDate, YYYY-MM-DD 형식의 유효한 날짜를 입력해 주세요.",
        "?startDate=2026-12-28&endDate=2026-12-01, endDate, 종료일은 시작일보다 빠를 수 없습니다.",
        "?startDate=2026-12-28&endDate=2026-12-29, endDate, 오늘까지의 날짜를 보내 주세요.",
    })
    void invalidPeriod(String query, String field, String message) throws Exception {
        // given
        long id = add("2026-12-28T14:00:00+09:00");

        // when & then
        remove(query)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"))
                .andExpect(jsonPath("$.data." + field).value(message));
        assertThat(replyIds()).containsExactly(id);
    }

    @Test
    @DisplayName("답글을 지워도 이번 달에 쓴 횟수와 차감 이력은 그대로다")
    void keepUsage() throws Exception {
        // given
        long id = add("2026-12-28T14:00:00+09:00");
        useOnce(id);

        // when
        remove("/" + id).andExpect(status().isOk());

        // then
        assertThat(
                        jdbc.sql(
                                        """
                                        SELECT u.used_count || '|' || h.status
                                        FROM monthly_usage u
                                        JOIN usage_history h ON h.monthly_usage_id = u.id
                                        WHERE u.member_id = ?
                                        """)
                                .param(memberId)
                                .query(String.class)
                                .list())
                .containsExactly("1|CONFIRMED");
    }

    @Test
    @DisplayName("리포트를 바꾸지 못하면 답글도 지우지 않는다")
    void rollback() throws Exception {
        // given
        long id = add("2026-12-28T14:00:00+09:00");
        willThrow(new IllegalStateException())
                .given(reportCommandService)
                .requestRefresh(anyLong(), any());

        // when & then
        for (String path : List.of("/" + id, "")) {
            remove(path).andExpect(status().isInternalServerError());
            assertThat(replyIds()).containsExactly(id);
            assertThat(detailCount(id)).isEqualTo(2);
        }
    }

    @Test
    @DisplayName("같은 답글을 동시에 지우면 한 요청만 성공하고 나머지는 404 응답을 받는다")
    void deleteConcurrently() throws Exception {
        for (int round = 0; round < 10; round++) {
            // given
            long id = add("2026-12-28T14:00:00+09:00");
            CountDownLatch start = new CountDownLatch(1);
            Callable<Integer> request =
                    () -> {
                        start.await();
                        return remove("/" + id).andReturn().getResponse().getStatus();
                    };

            // when
            try (var executor = Executors.newFixedThreadPool(2)) {
                Future<Integer> first = executor.submit(request);
                Future<Integer> second = executor.submit(request);
                start.countDown();

                // then
                assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 404);
            }
        }
    }

    private long createMember() {
        long id =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        jdbc.sql("INSERT INTO store (member_id) VALUES (?)").param(id).update();
        return id;
    }

    /** 원인과 분석값이 하나씩 있는 답글. */
    private long add(String createdAt) {
        long id =
                jdbc.sql(
                                """
                                INSERT INTO reply (store_id, request_key, review, content,
                                                   situation, created_at)
                                VALUES (?, gen_random_uuid(), '포장이 아쉬웠어요.', '죄송합니다.',
                                        'COMPLAINT', ?)
                                RETURNING id
                                """)
                        .params(storeId(), OffsetDateTime.parse(createdAt))
                        .query(Long.class)
                        .single();
        jdbc.sql("INSERT INTO reply_cause (reply_id, cause) VALUES (?, 'PACKAGING')")
                .param(id)
                .update();
        jdbc.sql(
                        "INSERT INTO reply_insight (reply_id, type, label, sentiment) VALUES (?, 'MENU', '라떼', 'BAD')")
                .param(id)
                .update();
        return id;
    }

    /** 이 답글을 만들 때 이번 달 횟수를 한 번 썼다. */
    private void useOnce(long replyId) {
        long usageId =
                jdbc.sql(
                                """
                                INSERT INTO monthly_usage (member_id, year_month, used_count)
                                VALUES (?, '2026-12', 1) RETURNING id
                                """)
                        .param(memberId)
                        .query(Long.class)
                        .single();
        long generationId =
                jdbc.sql(
                                """
                                INSERT INTO generation (member_id, request_key, type, status, input_hash)
                                VALUES (?, ?, 'REVIEW', 'SUCCEEDED', 'hash') RETURNING id
                                """)
                        .params(memberId, UUID.randomUUID())
                        .query(Long.class)
                        .single();
        jdbc.sql(
                        """
                        INSERT INTO usage_history (monthly_usage_id, generation_id, status)
                        VALUES (?, ?, 'CONFIRMED')
                        """)
                .params(usageId, generationId)
                .update();
        jdbc.sql("UPDATE reply SET generation_id = ? WHERE id = ?")
                .params(generationId, replyId)
                .update();
    }

    private void addReport(String yearMonth) {
        jdbc.sql(
                        """
                        INSERT INTO monthly_report (store_id, year_month, summary, improvement,
                                                    published_at, read_at)
                        VALUES (?, ?, '요약', '{"cause":"PACKAGING"}',
                                '2026-12-01T09:00:00+09:00', '2026-12-02T10:00:00+09:00')
                        """)
                .params(storeId(), yearMonth)
                .update();
    }

    private String report(String yearMonth) {
        return jdbc.sql(
                        """
                        SELECT concat_ws('|', coalesce(summary, 'null'),
                                         coalesce(improvement::text, 'null'),
                                         needs_refresh::text,
                                         (published_at = '2026-12-01T09:00:00+09:00'
                                          AND read_at = '2026-12-02T10:00:00+09:00')::text)
                        FROM monthly_report WHERE store_id = ? AND year_month = ?
                        """)
                .params(storeId(), yearMonth)
                .query(String.class)
                .single();
    }

    private long storeId() {
        return jdbc.sql("SELECT id FROM store WHERE member_id = ?")
                .param(memberId)
                .query(Long.class)
                .single();
    }

    private List<Long> replyIds() {
        return jdbc.sql("SELECT id FROM reply WHERE store_id = ? ORDER BY id")
                .param(storeId())
                .query(Long.class)
                .list();
    }

    /** 이 답글의 원인과 분석값 수. */
    private long detailCount(long replyId) {
        return jdbc.sql(
                        """
                        SELECT (SELECT count(*) FROM reply_cause WHERE reply_id = :id)
                             + (SELECT count(*) FROM reply_insight WHERE reply_id = :id)
                        """)
                .param("id", replyId)
                .query(Long.class)
                .single();
    }

    private ResultActions remove(String path) throws Exception {
        return mockMvc.perform(
                delete(URL + path)
                        .with(jwt().jwt(token -> token.subject(String.valueOf(memberId)))));
    }

    private static void expectNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REPLY_NOT_FOUND"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    private static void expectData(ResultActions result, String data) throws Exception {
        result.andExpect(status().isOk())
                .andExpect(
                        content()
                                .json(
                                        "{\"success\":true,\"code\":\"SUCCESS\",\"message\":\"요청에 성공했습니다.\",\"data\":"
                                                + data
                                                + "}",
                                        JsonCompareMode.STRICT));
    }
}
