package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReportApiTest {

    private static final String URL = "/api/v1/reports";
    private static final String NOVEMBER = URL + "/2026-11";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @MockitoBean private Clock clock;

    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        setNow("2026-12-28T15:00:00+09:00");
        memberId = createMember();
    }

    @Test
    @DisplayName("로그인하지 않으면 리포트를 볼 수 없다")
    void unauthorized() throws Exception {
        for (MockHttpServletRequestBuilder request :
                List.of(get(URL), get(NOVEMBER), patch(NOVEMBER + "/read"))) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        }
    }

    @Test
    @DisplayName("도착한 내 가게의 리포트만 최신순으로 보고, 없으면 빈 목록을 받는다")
    void list() throws Exception {
        // given
        expectData(call(get(URL)), "{\"items\":[]}");
        addReport("2026-10");
        addReport("2026-11");
        call(patch(URL + "/2026-10/read"));
        addUnpublishedReport("2026-12");
        addReportToOtherStore("2026-09");

        // when & then
        expectData(
                call(get(URL)),
                """
                {"items":[
                  {"yearMonth":"2026-11","publishedAt":"2026-12-01T00:00:00+09:00","isNew":true},
                  {"yearMonth":"2026-10","publishedAt":"2026-11-01T00:00:00+09:00","isNew":false}]}
                """);
    }

    @Test
    @DisplayName("월별 리포트를 자세히 본다")
    void detail() throws Exception {
        // given
        addReport("2026-10");
        add("2026-10-05T12:00:00+09:00", "쿠키가 맛있어요.", "PRAISE");
        add("2026-10-04T12:00:00+09:00", "포장이 뜯겼어요.", "COMPLAINT", "PACKAGING");
        addReport("2026-11");
        long praise = add("2026-11-26T12:00:00+09:00", "라떼 향이 좋아요.", "PRAISE");
        jdbc.sql("UPDATE reply SET rating = 5 WHERE id = ?").param(praise).update();
        addMenu(praise, "라떼", "GOOD");
        long complaint = add("2026-11-25T12:00:00+09:00", "음료가 샜어요.", "COMPLAINT", "PACKAGING");
        addMenu(complaint, "라떼", "BAD");
        add("2026-11-24T12:00:00+09:00", "늦고 다 터졌어요.", "SEVERE", "DELAY", "PACKAGING");
        addRequest(add("2026-11-23T12:00:00+09:00", "얼음 적게 주세요.", "REQUEST"), "얼음 적게");

        // when & then
        expectData(
                call(get(NOVEMBER)),
                """
                {"yearMonth":"2026-11",
                 "summary":"라떼 칭찬이 많았어요.",
                 "counts":{"total":4,"praise":1,"needsCheck":3},
                 "previousCounts":{"total":2,"praise":1,"needsCheck":1},
                 "situations":[
                   {"situation":"PRAISE","count":1},
                   {"situation":"COMPLAINT","count":1},
                   {"situation":"SEVERE","count":1},
                   {"situation":"REQUEST","count":1},
                   {"situation":"MALICIOUS","count":0}],
                 "topIssues":[
                   {"cause":"PACKAGING","count":2,"previousCount":1},
                   {"cause":"DELAY","count":1,"previousCount":0}],
                 "improvement":{"headline":"포장 의견이 늘었어요.",
                   "evidence":"음료가 샜다는 의견이 있었어요.",
                   "suggestedNotice":"뚜껑을 한 번 더 확인할게요."},
                 "menuReactions":[{"menu":"라떼","good":1,"bad":1}],
                 "praiseQuotes":[{"replyId":%d,"review":"라떼 향이 좋아요.","rating":5,
                   "createdAt":"2026-11-26T12:00:00+09:00"}],
                 "requests":[{"label":"얼음 적게","count":1}]}
                """
                        .formatted(praise));
    }

    @Test
    @DisplayName("같은 리뷰로 저장한 답글은 한 달에 마지막 것만 세고, 리뷰 없이 다듬은 답글은 세지 않는다")
    void sameReview() throws Exception {
        // given
        addReport("2026-10");
        add("2026-10-31T12:00:00+09:00", "라떼가 고소해요.", "PRAISE");
        addReport("2026-11");
        for (String createdAt : List.of("2026-11-01T12:00:00+09:00", "2026-11-02T12:00:00+09:00")) {
            long older = add(createdAt, "라떼가 고소해요.", "COMPLAINT", "TASTE");
            addMenu(older, "라떼", "BAD");
        }
        long latest = add("2026-11-02T12:00:00+09:00", "라떼가 고소해요.", "PRAISE");
        addMenu(latest, "라떼", "GOOD");
        add("2026-11-03T12:00:00+09:00", null, null);

        // when & then
        call(get(NOVEMBER))
                .andExpect(jsonPath("$.data.counts.total").value(1))
                .andExpect(jsonPath("$.data.counts.praise").value(1))
                .andExpect(jsonPath("$.data.previousCounts.total").value(1))
                .andExpect(jsonPath("$.data.topIssues").isEmpty())
                .andExpect(jsonPath("$.data.menuReactions[0].good").value(1))
                .andExpect(jsonPath("$.data.menuReactions[0].bad").value(0))
                .andExpect(jsonPath("$.data.praiseQuotes.length()").value(1))
                .andExpect(jsonPath("$.data.praiseQuotes[0].replyId").value(latest));
    }

    @Test
    @DisplayName("지난달 자료가 없으면 비교 값이 null이고, 지난달 답글을 모두 지웠으면 0이다")
    void previousMonth() throws Exception {
        // given
        addReport("2026-11");
        add("2026-11-10T12:00:00+09:00", "늦게 왔어요.", "COMPLAINT", "DELAY");

        // when & then
        call(get(NOVEMBER))
                .andExpect(jsonPath("$.data.previousCounts").value((Object) null))
                .andExpect(jsonPath("$.data.topIssues[0].previousCount").value((Object) null));

        addReport("2026-10");
        call(get(NOVEMBER))
                .andExpect(jsonPath("$.data.previousCounts.total").value(0))
                .andExpect(jsonPath("$.data.previousCounts.needsCheck").value(0))
                .andExpect(jsonPath("$.data.topIssues[0].previousCount").value(0));
    }

    @Test
    @DisplayName("답글을 지우면 문구를 비우고, 남은 답글로 다시 센다")
    void afterDelete() throws Exception {
        // given
        addReport("2026-11");
        long deleted = add("2026-11-20T12:00:00+09:00", "직원분이 친절해요.", "PRAISE");
        addMenu(deleted, "라떼", "GOOD");
        long left = add("2026-11-19T12:00:00+09:00", "쿠키가 맛있어요.", "PRAISE");

        // when
        call(delete("/api/v1/replies/" + deleted));

        // then
        call(get(NOVEMBER))
                .andExpect(jsonPath("$.data.summary").value((Object) null))
                .andExpect(jsonPath("$.data.improvement").value((Object) null))
                .andExpect(jsonPath("$.data.counts.total").value(1))
                .andExpect(jsonPath("$.data.menuReactions").isEmpty())
                .andExpect(jsonPath("$.data.praiseQuotes.length()").value(1))
                .andExpect(jsonPath("$.data.praiseQuotes[0].replyId").value(left));
    }

    @Test
    @DisplayName("답글을 모두 지운 달도 리포트는 남고 0건으로 본다")
    void afterDeleteAll() throws Exception {
        // given
        addReport("2026-11");
        add("2026-11-20T12:00:00+09:00", "늦게 왔어요.", "COMPLAINT", "DELAY");

        // when
        call(delete("/api/v1/replies"));

        // then
        expectData(
                call(get(NOVEMBER)),
                """
                {"yearMonth":"2026-11","summary":null,
                 "counts":{"total":0,"praise":0,"needsCheck":0},"previousCounts":null,
                 "situations":[
                   {"situation":"PRAISE","count":0},{"situation":"COMPLAINT","count":0},
                   {"situation":"SEVERE","count":0},{"situation":"REQUEST","count":0},
                   {"situation":"MALICIOUS","count":0}],
                 "topIssues":[],"improvement":null,"menuReactions":[],"praiseQuotes":[],
                 "requests":[]}
                """);
        call(get(URL)).andExpect(jsonPath("$.data.items.length()").value(1));
    }

    @Test
    @DisplayName("문구를 다시 만들어야 하는 동안에는 저장된 문구가 있어도 보내지 않는다")
    void needsRefresh() throws Exception {
        addReport("2026-11");
        jdbc.sql("UPDATE monthly_report SET needs_refresh = true WHERE store_id = ?")
                .param(storeId())
                .update();

        call(get(NOVEMBER))
                .andExpect(jsonPath("$.data.summary").value((Object) null))
                .andExpect(jsonPath("$.data.improvement").value((Object) null));
    }

    @Test
    @DisplayName("한국 시간으로 그 달에 저장한 답글만 센다")
    void month() throws Exception {
        // given
        addReport("2026-11");
        add("2026-10-31T23:59:59.999999+09:00", "10월 리뷰", "PRAISE");
        add("2026-11-01T00:00:00+09:00", "11월 첫 리뷰", "PRAISE");
        add("2026-11-30T23:59:59.999999+09:00", "11월 마지막 리뷰", "PRAISE");
        add("2026-12-01T00:00:00+09:00", "12월 리뷰", "PRAISE");

        // when & then
        call(get(NOVEMBER))
                .andExpect(jsonPath("$.data.counts.total").value(2))
                .andExpect(jsonPath("$.data.previousCounts.total").value(1))
                .andExpect(jsonPath("$.data.praiseQuotes[0].review").value("11월 마지막 리뷰"))
                .andExpect(jsonPath("$.data.praiseQuotes[1].review").value("11월 첫 리뷰"));
    }

    @Test
    @DisplayName("개인정보를 지워 빈 글이 된 리뷰는 각각 건수에 넣고 칭찬 리뷰로 보여 주지 않는다")
    void blankReview() throws Exception {
        // given
        addReport("2026-11");
        add("2026-11-01T12:00:00+09:00", "라떼가 고소해요.", "PRAISE");
        add("2026-11-02T12:00:00+09:00", "쿠키가 맛있어요.", "PRAISE");
        add("2026-11-03T12:00:00+09:00", "", "PRAISE");
        add("2026-11-04T12:00:00+09:00", "", "COMPLAINT");

        // when & then
        call(get(NOVEMBER))
                .andExpect(jsonPath("$.data.counts.total").value(4))
                .andExpect(jsonPath("$.data.counts.praise").value(3))
                .andExpect(values("praiseQuotes[*].review", "쿠키가 맛있어요.", "라떼가 고소해요."));
    }

    @Test
    @DisplayName("원인, 메뉴, 요청은 많은 순으로 3개, 칭찬 리뷰는 최신순으로 2개까지 준다")
    void limits() throws Exception {
        // given
        addReport("2026-11");
        add("2026-11-01T12:00:00+09:00", "리뷰 1", "MALICIOUS", "SERVICE", "PRICE");
        add("2026-11-02T12:00:00+09:00", "리뷰 2", "SEVERE", "SERVICE", "HYGIENE");
        add("2026-11-03T12:00:00+09:00", "리뷰 3", "COMPLAINT", "TASTE");
        long request = add("2026-11-04T12:00:00+09:00", "리뷰 4", "REQUEST", "DELIVERY");
        long first = add("2026-11-05T12:00:00+09:00", "리뷰 5", "PRAISE", "DELIVERY");
        long second = add("2026-11-06T12:00:00+09:00", "리뷰 6", "PRAISE", "DELIVERY");
        long third = add("2026-11-07T12:00:00+09:00", "리뷰 7", "PRAISE");
        for (String menu : List.of("쿠키", "라떼", "스콘", "빙수")) {
            addMenu(first, menu, "GOOD");
            addMenu(third, menu, "BAD");
        }
        addMenu(second, "쿠키", "GOOD");
        for (String label : List.of("얼음 적게", "덜 달게", "수저 빼기", "빨대 빼기")) {
            addRequest(request, label);
        }
        addRequest(second, "수저 빼기");

        // when & then
        call(get(NOVEMBER))
                .andExpect(values("topIssues[*].cause", "SERVICE", "TASTE", "HYGIENE"))
                .andExpect(values("topIssues[*].count", 2, 1, 1))
                .andExpect(values("menuReactions[*].menu", "쿠키", "라떼", "빙수"))
                .andExpect(values("menuReactions[*].good", 2, 1, 1))
                .andExpect(values("menuReactions[*].bad", 1, 1, 1))
                .andExpect(values("praiseQuotes[*].review", "리뷰 7", "리뷰 6"))
                .andExpect(values("requests[*].label", "수저 빼기", "덜 달게", "빨대 빼기"))
                .andExpect(values("requests[*].count", 2, 1, 1));
    }

    @Test
    @DisplayName("답글이 많아도 답글마다 따로 조회하지 않는다")
    void queriesInBatch() throws Exception {
        // given
        addReport("2026-11");
        for (int i = 0; i < 20; i++) {
            addMenu(add("2026-11-10T12:00:00+09:00", "리뷰 " + i, "COMPLAINT", "TASTE"), "라떼", "BAD");
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        // when
        call(get(NOVEMBER)).andExpect(jsonPath("$.data.menuReactions[0].bad").value(20));

        // then: 리포트, 이달 답글, 지난달 답글, 지난달 리포트, 분석값
        long queries = statistics.getPrepareStatementCount();
        statistics.setStatisticsEnabled(false);
        assertThat(queries).isEqualTo(5);
    }

    @Test
    @DisplayName("여러 번 읽어도 처음 읽은 시각을 유지하고, 조회만 하면 읽음으로 바뀌지 않는다")
    void read() throws Exception {
        // given
        addReport("2026-10");
        addReport("2026-11");
        call(get(NOVEMBER));
        call(get(URL)).andExpect(jsonPath("$.data.items[0].isNew").value(true));

        // when
        expectData(call(patch(NOVEMBER + "/read")), "null");
        setNow("2026-12-29T09:00:00+09:00");
        expectData(call(patch(NOVEMBER + "/read")), "null");

        // then
        assertThat(readAt("2026-11")).isEqualTo(Instant.parse("2026-12-28T06:00:00Z"));
        assertThat(readAt("2026-10")).isNull();
        call(get(URL)).andExpect(jsonPath("$.data.items[0].isNew").value(false));
    }

    @Test
    @DisplayName("리포트가 없거나 아직 도착하지 않은 달, 다른 가게의 리포트는 똑같이 404 응답을 받는다")
    void notFound() throws Exception {
        // given
        addUnpublishedReport("2026-12");
        long otherMemberId = addReportToOtherStore("2026-11");

        // when & then
        for (String yearMonth : List.of("2026-10", "2026-11", "2026-12", "0000-01", "9999-12")) {
            expectNotFound(call(get(URL + "/" + yearMonth)));
            expectNotFound(call(patch(URL + "/" + yearMonth + "/read")));
        }
        memberId = otherMemberId;
        assertThat(readAt("2026-11")).isNull();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"2026-13", "2026-00", "2026-1", "26-11", "202611", "+2026-11", "２０２６-11"})
    @DisplayName("월 형식이 틀리면 400 응답을 받는다")
    void invalidMonth(String yearMonth) throws Exception {
        for (ResultActions result :
                List.of(
                        call(get(URL + "/{yearMonth}", yearMonth)),
                        call(patch(URL + "/{yearMonth}/read", yearMonth)))) {
            result.andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        }
    }

    private ResultActions call(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(
                request.with(jwt().jwt(jwt -> jwt.subject(String.valueOf(memberId)))));
    }

    /** 값의 순서까지 같은지 본다. */
    private static ResultMatcher values(String path, Object... expected) {
        return jsonPath("$.data." + path, contains(expected));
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

    private void expectNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REPORT_NOT_FOUND"));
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

    /** 다음 달 1일 0시에 도착한 리포트. */
    private void addReport(String yearMonth) {
        jdbc.sql(
                        """
                        INSERT INTO monthly_report (store_id, year_month, summary, improvement,
                                                    published_at)
                        VALUES (?, ?, '라떼 칭찬이 많았어요.',
                                '{"headline":"포장 의견이 늘었어요.",
                                  "evidence":"음료가 샜다는 의견이 있었어요.",
                                  "suggestedNotice":"뚜껑을 한 번 더 확인할게요."}',
                                (?::timestamp + interval '1 month') AT TIME ZONE 'Asia/Seoul')
                        """)
                .params(storeId(), yearMonth, yearMonth + "-01")
                .update();
    }

    private void addUnpublishedReport(String yearMonth) {
        jdbc.sql("INSERT INTO monthly_report (store_id, year_month) VALUES (?, ?)")
                .params(storeId(), yearMonth)
                .update();
    }

    private long addReportToOtherStore(String yearMonth) {
        long me = memberId;
        long other = createMember();
        memberId = other;
        addReport(yearMonth);
        memberId = me;
        return other;
    }

    private long add(String createdAt, String review, String situation, String... causes) {
        long id =
                jdbc.sql(
                                """
                                INSERT INTO reply (store_id, request_key, review, content,
                                                   situation, created_at)
                                VALUES (?, gen_random_uuid(), ?, '감사합니다.', ?, ?)
                                RETURNING id
                                """)
                        .params(storeId(), review, situation, OffsetDateTime.parse(createdAt))
                        .query(Long.class)
                        .single();
        for (String cause : causes) {
            jdbc.sql("INSERT INTO reply_cause (reply_id, cause) VALUES (?, ?)")
                    .params(id, cause)
                    .update();
        }
        return id;
    }

    private void addMenu(long replyId, String menu, String sentiment) {
        addInsight(replyId, "MENU", menu, sentiment);
    }

    private void addRequest(long replyId, String label) {
        addInsight(replyId, "REQUEST", label, null);
    }

    private void addInsight(long replyId, String type, String label, String sentiment) {
        jdbc.sql("INSERT INTO reply_insight (reply_id, type, label, sentiment) VALUES (?, ?, ?, ?)")
                .params(replyId, type, label, sentiment)
                .update();
    }

    private long storeId() {
        return jdbc.sql("SELECT id FROM store WHERE member_id = ?")
                .param(memberId)
                .query(Long.class)
                .single();
    }

    private Instant readAt(String yearMonth) {
        OffsetDateTime readAt =
                jdbc.sql("SELECT read_at FROM monthly_report WHERE store_id = ? AND year_month = ?")
                        .params(storeId(), yearMonth)
                        .query((row, index) -> row.getObject(1, OffsetDateTime.class))
                        .list()
                        .getFirst();
        return readAt == null ? null : readAt.toInstant();
    }
}
