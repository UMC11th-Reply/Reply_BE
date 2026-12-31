package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReplyQueryApiTest {

    private static final String URL = "/api/v1/replies";
    private static final String REVIEW = "포장이 아쉬웠어요.";
    private static final String CONTENT = "불편을 드려 죄송합니다.";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @MockitoBean private Clock clock;

    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.instant()).willReturn(Instant.parse("2026-12-28T06:00:00Z"));
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        memberId = createMember();
    }

    @Test
    @DisplayName("로그인하지 않으면 답글을 볼 수 없다")
    void unauthorized() throws Exception {
        for (String url : List.of(URL, URL + "/1")) {
            mockMvc.perform(get(url))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        }
    }

    @Test
    @DisplayName("저장한 답글이 없으면 빈 목록을 받는다")
    void empty() throws Exception {
        expectData(
                find(), "{\"totalCount\":0,\"items\":[],\"nextCursor\":null,\"causeCounts\":[]}");
    }

    @Test
    @DisplayName("리뷰 없이 다듬은 답글까지 내 가게의 답글만 최신순으로 본다")
    void list() throws Exception {
        // given
        long polished = add("2026-12-20T10:00:00+09:00", null, "감사합니다.", null, null, false);
        long complaint =
                add(
                        "2026-12-28T14:00:00.987654+09:00",
                        REVIEW,
                        CONTENT,
                        3,
                        "COMPLAINT",
                        true,
                        "DELAY",
                        "PACKAGING");
        addToOtherStore();

        // when & then
        expectData(
                find(),
                """
                {"totalCount":2,"nextCursor":null,"items":[
                  {"id":%d,"review":"포장이 아쉬웠어요.","content":"불편을 드려 죄송합니다.","rating":3,
                   "situation":"COMPLAINT","causes":["PACKAGING","DELAY"],"urgent":true,
                   "createdAt":"2026-12-28T14:00:00+09:00"},
                  {"id":%d,"review":null,"content":"감사합니다.","rating":null,
                   "situation":null,"causes":[],"urgent":false,
                   "createdAt":"2026-12-20T10:00:00+09:00"}],
                 "causeCounts":[{"cause":"PACKAGING","count":1},{"cause":"DELAY","count":1}]}
                """
                        .formatted(complaint, polished));
    }

    @Test
    @DisplayName("저장 시각이 같아도 페이지 사이에 빠지거나 겹치지 않는다")
    void paging() throws Exception {
        // given
        List<Long> ids = new ArrayList<>();
        ids.add(add("2026-12-28T14:06:00.123455+09:00", "PRAISE"));
        for (int i = 0; i < 4; i++) {
            ids.add(add("2026-12-28T14:06:00.123456+09:00", "PRAISE"));
        }

        // when
        List<Long> found = new ArrayList<>();
        List<Integer> pageSizes = new ArrayList<>();
        String cursor = null;
        do {
            ResultActions result =
                    cursor == null ? find("size", "2") : find("size", "2", "cursor", cursor);
            result.andExpect(jsonPath("$.data.totalCount").value(5));
            List<Long> page = idsOf(result);
            found.addAll(page);
            pageSizes.add(page.size());
            cursor = read(result, "$.data.nextCursor");
        } while (cursor != null && found.size() <= ids.size());

        // then
        assertThat(found).containsExactlyElementsOf(ids.reversed());
        assertThat(pageSizes).containsExactly(2, 2, 1);
    }

    @Test
    @DisplayName("다음 페이지를 보기 전에 새 답글을 저장해도 목록이 밀리지 않는다")
    void pagingWithNewReply() throws Exception {
        // given
        long first = add("2026-12-26T00:00:00+09:00", "PRAISE");
        add("2026-12-27T00:00:00+09:00", "PRAISE");
        String cursor = read(find("size", "1"), "$.data.nextCursor");

        // when
        add("2026-12-28T00:00:00+09:00", "PRAISE");

        // then
        ResultActions result = find("size", "1", "cursor", cursor);
        assertThat(idsOf(result)).containsExactly(first);
        result.andExpect(jsonPath("$.data.nextCursor").isEmpty());
    }

    @Test
    @DisplayName("기본은 20건이고, 많이 달라고 해도 100건까지만 준다")
    void pageSize() throws Exception {
        for (int i = 0; i < 101; i++) {
            add("2026-12-28T00:00:00+09:00", "COMPLAINT", "TASTE");
        }

        assertThat(idsOf(find())).hasSize(20);
        ResultActions result = find("size", String.valueOf(Integer.MAX_VALUE));
        assertThat(idsOf(result)).hasSize(100);
        result.andExpect(jsonPath("$.data.nextCursor").isNotEmpty());
    }

    @Test
    @DisplayName("답글이 많아도 원인을 답글마다 따로 조회하지 않는다")
    void causesInBatch() throws Exception {
        // given
        for (int i = 0; i < 20; i++) {
            add("2026-12-28T00:00:00+09:00", "COMPLAINT", "TASTE");
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        // when
        find().andExpect(jsonPath("$.data.items[19].causes[0]").value("TASTE"));

        // then: 목록, 원인, 전체 건수, 원인별 건수
        long queries = statistics.getPrepareStatementCount();
        statistics.setStatisticsEnabled(false);
        assertThat(queries).isEqualTo(4);
    }

    @ParameterizedTest
    @DisplayName("리뷰나 답글에 들어 있는 말을 글자 그대로 찾는다")
    @CsvSource(
            delimiter = '|',
            ignoreLeadingAndTrailingWhitespace = false,
            value = {
                "고소|0",
                "\u1100\u1169\u1109\u1169|0",
                "\u110c\u116c\u1109\u1169\u11bc|1",
                "죄송|1",
                " Latte |0",
                "0%|2",
                "_|2",
                "!|2",
                "'\\'|2",
                "없는 말|",
                "  |0 1 2",
            })
    void keyword(String keyword, String expected) throws Exception {
        // given
        List<Long> ids =
                List.of(
                        addText("LATTE가 고소했어요.", "감사합니다."),
                        addText("늦게 왔어요.", decomposed("죄송합니다.")),
                        addText("쿠폰_100%\\ 최고!", "감사합니다."));

        // when
        List<Long> found = idsOf(find("keyword", keyword));

        // then
        List<Long> matched =
                expected == null
                        ? List.of()
                        : List.of(expected.split(" ")).stream()
                                .map(index -> ids.get(Integer.parseInt(index)))
                                .toList();
        assertThat(found).containsExactlyInAnyOrderElementsOf(matched);
    }

    @Test
    @DisplayName("필터를 여러 개 고르면 하나라도 맞는 답글을 본다")
    void filters() throws Exception {
        // given
        long praise = add("2026-12-01T00:00:00+09:00", "PRAISE");
        long complaint = add("2026-12-02T00:00:00+09:00", "COMPLAINT");
        long severe = add("2026-12-03T00:00:00+09:00", "SEVERE");
        long request = add("2026-12-04T00:00:00+09:00", "REQUEST");
        long malicious = add("2026-12-05T00:00:00+09:00", "MALICIOUS");
        long urgent =
                add("2026-12-06T00:00:00+09:00", REVIEW, CONTENT, null, "REQUEST", true, "TASTE");
        add("2026-12-07T00:00:00+09:00", null, CONTENT, null, null, false);

        // when & then
        assertThat(idsOf(find("filters", "PRAISE"))).containsExactly(praise);
        assertThat(idsOf(find("filters", "URGENT"))).containsExactly(urgent);
        assertThat(idsOf(find("filters", "PRAISE", "filters", "URGENT")))
                .containsExactly(urgent, praise);
        assertThat(idsOf(find("filters", "COMPLAINT", "filters", "SEVERE", "filters", "MALICIOUS")))
                .containsExactly(malicious, severe, complaint);
        assertThat(idsOf(find("filters", "REQUEST", "filters", "", "filters", "URGENT")))
                .containsExactly(urgent, request);
        assertThat(idsOf(find("filters", "", "cause", ""))).hasSize(7);
    }

    @Test
    @DisplayName("검색어, 필터, 원인, 월을 함께 보내면 모두 맞는 답글만 본다")
    void allConditions() throws Exception {
        // given
        long matched = add("2026-12-10T00:00:00+09:00", "COMPLAINT", "PACKAGING", "DELAY");
        add("2026-11-10T00:00:00+09:00", "COMPLAINT", "PACKAGING");
        add("2026-12-10T00:00:00+09:00", "PRAISE", "PACKAGING");
        add("2026-12-10T00:00:00+09:00", "COMPLAINT", "TASTE");
        add("2026-12-10T00:00:00+09:00", "양이 적어요.", CONTENT, 2, "COMPLAINT", false, "PACKAGING");

        // when
        ResultActions result =
                find(
                        "keyword",
                        "포장",
                        "filters",
                        "COMPLAINT",
                        "cause",
                        "PACKAGING",
                        "yearMonth",
                        "2026-12");

        // then
        assertThat(idsOf(result)).containsExactly(matched);
        result.andExpect(jsonPath("$.data.totalCount").value(1));
    }

    @Test
    @DisplayName("월과 날짜는 한국 시간으로 나누고 종료일 당일까지 포함한다")
    void period() throws Exception {
        // given
        long november = add("2026-11-30T23:59:59.999999+09:00", "PRAISE");
        long firstDay = add("2026-12-01T00:00:00+09:00", "PRAISE");
        long lastDay = add("2026-12-28T14:59:59.999999+09:00", "PRAISE");

        // when & then
        assertThat(idsOf(find("yearMonth", "2026-11"))).containsExactly(november);
        assertThat(idsOf(find("yearMonth", "2026-12"))).containsExactly(lastDay, firstDay);
        assertThat(idsOf(find("yearMonth", "9999-12"))).isEmpty();
        assertThat(idsOf(find("startDate", "2026-12-01", "endDate", "2026-12-28")))
                .containsExactly(lastDay, firstDay);
        assertThat(idsOf(find("startDate", "2026-11-30", "endDate", "2026-11-30")))
                .containsExactly(november);
        assertThat(idsOf(find("startDate", "0000-01-01", "endDate", "2026-12-01")))
                .containsExactly(firstDay, november);
    }

    @Test
    @DisplayName("원인별 건수는 검색어와 기간에 맞는 불만 답글로만 세고 많은 순으로 준다")
    void causeCounts() throws Exception {
        // given
        add("2026-12-01T00:00:00+09:00", "COMPLAINT", "PRICE", "MISSING");
        add("2026-12-02T00:00:00+09:00", "SEVERE", "PRICE");
        String content = decomposed("포장을 다시 살피겠습니다.");
        add("2026-12-03T00:00:00+09:00", null, content, null, "MALICIOUS", false, "TASTE");
        add("2026-12-04T00:00:00+09:00", "PRAISE", "TASTE");
        add("2026-12-05T00:00:00+09:00", "REQUEST", "TASTE");
        add("2026-11-30T00:00:00+09:00", "COMPLAINT", "TASTE");
        add("2026-12-06T00:00:00+09:00", "양이 적어요.", CONTENT, 1, "SEVERE", false, "QUANTITY");
        addToOtherStore();

        // when
        ResultActions result =
                find(
                        "keyword",
                        "포장",
                        "yearMonth",
                        "2026-12",
                        "filters",
                        "PRAISE",
                        "cause",
                        "TASTE");

        // then
        result.andExpect(jsonPath("$.data.totalCount").value(1));
        assertThat(JsonPath.<List<Object>>read(bodyOf(result), "$.data.causeCounts").toString())
                .isEqualTo(
                        "[{\"cause\":\"PRICE\",\"count\":2},{\"cause\":\"TASTE\",\"count\":1},"
                                + "{\"cause\":\"MISSING\",\"count\":1}]");
    }

    @ParameterizedTest
    @DisplayName("월과 기간이 올바르지 않으면 틀린 값을 알려 준다")
    @CsvSource(
            nullValues = "-",
            value = {
                "2026-13, -, -, yearMonth, YYYY-MM 형식의 유효한 월을 입력해 주세요.",
                "26-12, -, -, yearMonth, YYYY-MM 형식의 유효한 월을 입력해 주세요.",
                "+999999999-12, -, -, yearMonth, YYYY-MM 형식의 유효한 월을 입력해 주세요.",
                "'', -, -, yearMonth, YYYY-MM 형식의 유효한 월을 입력해 주세요.",
                "2026-12, 2026-12-01, 2026-12-28, yearMonth, 월과 기간은 함께 보낼 수 없습니다.",
                "2026-12, 2026-12-01, -, yearMonth, 월과 기간은 함께 보낼 수 없습니다.",
                "-, 2026-12-01, -, endDate, 시작일과 종료일을 함께 보내 주세요.",
                "-, -, 2026-12-28, startDate, 시작일과 종료일을 함께 보내 주세요.",
                "-, 2026-12-02, 2026-12-01, endDate, 종료일은 시작일보다 빠를 수 없습니다.",
                "-, 2026-12-29, 2026-12-29, startDate, 오늘까지의 날짜를 보내 주세요.",
                "-, 2026-12-28, 2026-12-29, endDate, 오늘까지의 날짜를 보내 주세요.",
                "-, 2026-02-30, 2026-12-28, startDate, YYYY-MM-DD 형식의 유효한 날짜를 입력해 주세요.",
                "-, 2026-12-01, 2026-12-1, endDate, YYYY-MM-DD 형식의 유효한 날짜를 입력해 주세요.",
                "-, -999999999-01-01, 2026-12-28, startDate, YYYY-MM-DD 형식의 유효한 날짜를 입력해 주세요.",
            })
    void invalidPeriod(
            String yearMonth, String startDate, String endDate, String field, String message)
            throws Exception {
        // given
        List<String> params = new ArrayList<>();
        if (yearMonth != null) {
            params.addAll(List.of("yearMonth", yearMonth));
        }
        if (startDate != null) {
            params.addAll(List.of("startDate", startDate));
        }
        if (endDate != null) {
            params.addAll(List.of("endDate", endDate));
        }

        // when & then
        expectInvalid(find(params.toArray(String[]::new)), field, message);
    }

    @Test
    @DisplayName("필터, 원인, 크기, 커서, 검색어가 올바르지 않으면 틀린 값을 알려 준다")
    void invalidInput() throws Exception {
        String wrongFormat = "값의 형식을 확인해 주세요.";
        expectInvalid(find("filters", "PRAISE", "filters", "ANGRY"), "filters", wrongFormat);
        expectInvalid(find("filters", "0"), "filters", wrongFormat);
        expectInvalid(find("cause", "맛"), "cause", wrongFormat);
        expectInvalid(find("size", "a"), "size", wrongFormat);
        expectInvalid(find("size", "0"), "size", "1 이상이어야 합니다.");
        expectInvalid(find("cursor", "YWJj"), "cursor", "받은 nextCursor를 그대로 보내 주세요.");
        expectInvalid(find("keyword", "포장\0"), "keyword", "쓸 수 없는 문자가 있습니다.");
    }

    @Test
    @DisplayName("답글 하나를 자세히 본다")
    void detail() throws Exception {
        // given
        long complaint =
                add(
                        "2026-12-28T14:00:00+09:00",
                        REVIEW,
                        CONTENT,
                        3,
                        "COMPLAINT",
                        true,
                        "DELAY",
                        "PACKAGING");
        long polished = add("2026-12-20T10:00:00+09:00", null, CONTENT, null, null, false);

        // when & then
        expectData(
                find(get(URL + "/" + complaint)),
                """
                {"id":%d,"review":"포장이 아쉬웠어요.","content":"불편을 드려 죄송합니다.","rating":3,
                 "situation":"COMPLAINT","causes":["PACKAGING","DELAY"],"urgent":true,
                 "createdAt":"2026-12-28T14:00:00+09:00"}
                """
                        .formatted(complaint));
        expectData(
                find(get(URL + "/" + polished)),
                """
                {"id":%d,"review":null,"content":"불편을 드려 죄송합니다.","rating":null,
                 "situation":null,"causes":[],"urgent":false,
                 "createdAt":"2026-12-20T10:00:00+09:00"}
                """
                        .formatted(polished));
    }

    @Test
    @DisplayName("없는 답글과 다른 가게의 답글은 똑같이 404 응답을 받는다")
    void detailNotFound() throws Exception {
        for (long id : List.of(Long.MAX_VALUE, addToOtherStore())) {
            find(get(URL + "/" + id))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("REPLY_NOT_FOUND"))
                    .andExpect(jsonPath("$.data").isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "a", "9223372036854775808"})
    @DisplayName("답글 번호가 올바르지 않으면 400 응답을 받는다")
    void invalidId(String id) throws Exception {
        find(get(URL + "/" + id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("답글을 찾거나 잘못 찾아도 리뷰와 답글을 로그에 남기지 않는다")
    void noReviewInLog(CapturedOutput output) throws Exception {
        // given
        long id = add("2026-12-28T14:00:00+09:00", "COMPLAINT", "PACKAGING");

        // when
        find("keyword", REVIEW).andExpect(status().isOk());
        find("keyword", REVIEW + "\0").andExpect(status().isBadRequest());
        find("keyword", REVIEW, "size", "a").andExpect(status().isBadRequest());
        find(get(URL + "/" + id)).andExpect(status().isOk());

        // then
        assertThat(output).doesNotContain(REVIEW, CONTENT);
    }

    private long createMember() {
        long id =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        jdbc.sql("INSERT INTO store (member_id) VALUES (?)").param(id).update();
        return id;
    }

    private long addToOtherStore() {
        long me = memberId;
        memberId = createMember();
        long id = add("2026-12-28T00:00:00+09:00", "COMPLAINT", "HYGIENE");
        memberId = me;
        return id;
    }

    /** 자모가 나뉜 한글 */
    private static String decomposed(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD);
    }

    private long addText(String review, String content) {
        return add("2026-12-28T00:00:00+09:00", review, content, null, "PRAISE", false);
    }

    private long add(String createdAt, String situation, String... causes) {
        return add(createdAt, REVIEW, CONTENT, null, situation, false, causes);
    }

    private long add(
            String createdAt,
            String review,
            String content,
            Integer rating,
            String situation,
            boolean urgent,
            String... causes) {
        long id =
                jdbc.sql(
                                """
                                INSERT INTO reply (store_id, request_key, review, content, rating,
                                                   situation, urgent, created_at)
                                SELECT id, gen_random_uuid(), ?, ?, ?, ?, ?, ?
                                FROM store WHERE member_id = ?
                                RETURNING id
                                """)
                        .params(
                                review,
                                content,
                                rating,
                                situation,
                                urgent,
                                OffsetDateTime.parse(createdAt),
                                memberId)
                        .query(Long.class)
                        .single();
        for (String cause : causes) {
            jdbc.sql("INSERT INTO reply_cause (reply_id, cause) VALUES (?, ?)")
                    .params(id, cause)
                    .update();
        }
        return id;
    }

    /** 이름과 값을 번갈아 보낸다. */
    private ResultActions find(String... params) throws Exception {
        MockHttpServletRequestBuilder request = get(URL);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return find(request);
    }

    private ResultActions find(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(login()));
    }

    private RequestPostProcessor login() {
        return jwt().jwt(token -> token.subject(String.valueOf(memberId)));
    }

    private static List<Long> idsOf(ResultActions result) throws Exception {
        result.andExpect(status().isOk());
        List<Number> ids = read(result, "$.data.items[*].id");
        return ids.stream().map(Number::longValue).toList();
    }

    private static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(bodyOf(result), path);
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private static void expectInvalid(ResultActions result, String field, String message)
            throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(
                        content()
                                .json(
                                        """
                                        {"success":false,"code":"COMMON_INVALID_INPUT",
                                         "message":"입력값이 올바르지 않습니다.","data":{"%s":"%s"}}
                                        """
                                                .formatted(field, message),
                                        JsonCompareMode.STRICT));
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
