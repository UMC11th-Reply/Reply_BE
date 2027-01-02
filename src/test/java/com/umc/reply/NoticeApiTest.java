package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class NoticeApiTest {

    private static final String URL = "/api/v1/stores/me/notices";
    private static final String PINNED =
            "{\"content\":\"고정\",\"insertion\":\"WHEN_RELATED\",\"pinned\":true}";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @MockitoBean private Clock clock;

    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        setNow("2026-12-30T00:00:00+09:00");
        createMember();
    }

    @Test
    @DisplayName("로그인하지 않으면 공지를 볼 수 없다")
    void unauthorized() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("공지를 등록한 적이 없으면 빈 목록과 null을 받는다")
    void empty() throws Exception {
        list().andExpect(status().isOk())
                .andExpect(
                        content()
                                .json(
                                        """
                                        {"success":true,"code":"SUCCESS","message":"요청에 성공했습니다.",
                                         "data":{"enabled":true,"updatedAt":null,"items":[]}}
                                        """,
                                        JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("추가한 공지를 201로 응답하고 목록에서 같은 값을 본다")
    void create() throws Exception {
        // when
        ResultActions created = send(post(URL), notice(" 쿠키를 드려요. ", "2026-12-30", "2026-12-30"));

        // then
        long id = idOf(created);
        String item =
                """
                {"id":%d,"content":"쿠키를 드려요.","insertion":"WHEN_RELATED","pinned":false,
                 "startDate":"2026-12-30","endDate":"2026-12-30","status":"ONGOING"}
                """
                        .formatted(id);
        created.andExpect(status().isCreated())
                .andExpect(content().json("{\"data\":" + item + "}"));
        list().andExpect(
                        content()
                                .json(
                                        """
                                        {"success":true,"code":"SUCCESS","message":"요청에 성공했습니다.",
                                         "data":{"enabled":true,"updatedAt":"2026-12-30T00:00:00+09:00",
                                         "items":[%s]}}
                                        """
                                                .formatted(item),
                                        JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("고정하면 보낸 날짜를 저장하지 않는다")
    void createPinned() throws Exception {
        send(
                        post(URL),
                        """
                        {"content":"고정","insertion":"WHEN_RELATED","pinned":true,
                         "startDate":"2020-01-01","endDate":"2020-01-01"}
                        """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.startDate").isEmpty())
                .andExpect(jsonPath("$.data.endDate").isEmpty())
                .andExpect(jsonPath("$.data.status").value("ONGOING"));
    }

    @ParameterizedTest
    @DisplayName("추가할 값이 틀리면 틀린 칸을 알려준다")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    {"content":" ","insertion":"WHEN_RELATED","pinned":true}   | content
                    {"content":"가\\u0000","insertion":"WHEN_RELATED","pinned":true} | content
                    {"content":"가\\uD83D","insertion":"WHEN_RELATED","pinned":true} | content
                    {"content":"12345678901234567890123456789012345678901","insertion":"WHEN_RELATED","pinned":true} | content
                    {"content":"공지","pinned":true}                           | insertion
                    {"content":"공지","insertion":"WHEN_RELATED"}              | pinned
                    {"content":"공지","insertion":"WHEN_RELATED","pinned":false,"endDate":"2026-12-31"}   | startDate
                    {"content":"공지","insertion":"WHEN_RELATED","pinned":false,"startDate":"2026-12-31"} | endDate
                    {"content":"공지","insertion":"WHEN_RELATED","pinned":false,"startDate":"2026-12-29","endDate":"2026-12-31"} | startDate
                    {"content":"공지","insertion":"WHEN_RELATED","pinned":false,"startDate":"2027-01-02","endDate":"2027-01-01"} | endDate
                    """)
    void createInvalid(String body, String field) throws Exception {
        send(post(URL), body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"))
                .andExpect(jsonPath("$.data." + field).isNotEmpty());
    }

    @Test
    @DisplayName("넣는 방식을 숫자로 보내면 400 응답을 받는다")
    void numericInsertion() throws Exception {
        send(post(URL), "{\"content\":\"공지\",\"insertion\":0,\"pinned\":true}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @Test
    @DisplayName("고정, 진행 중·예정, 최근에 끝난 순서로 보여 준다")
    void order() throws Exception {
        // given
        long endedEarlier = add(notice("먼저 끝남", "2026-12-30", "2026-12-30"));
        long endedLater = add(notice("나중에 끝남", "2026-12-30", "2026-12-31"));
        long scheduled = add(notice("예정", "2027-01-20", "2027-01-31"));
        long ongoing = add(notice("진행 중", "2026-12-30", "2027-01-31"));
        long pinned = add(PINNED);

        // when
        setNow("2027-01-01T00:00:00+09:00");

        // then
        list().andExpect(
                        jsonPath(
                                "$.data.items[*].id",
                                contains(
                                        ids(pinned, scheduled, ongoing, endedLater, endedEarlier))))
                .andExpect(
                        jsonPath(
                                "$.data.items[*].status",
                                contains("ONGOING", "SCHEDULED", "ONGOING", "ENDED", "ENDED")));
    }

    @Test
    @DisplayName("끝나는 날 한국 시간 자정이 지나야 종료가 된다")
    void endOfDay() throws Exception {
        // given
        add(notice("오늘까지", "2026-12-30", "2026-12-30"));

        // when & then
        setNow("2026-12-30T23:59:59+09:00");
        list().andExpect(jsonPath("$.data.items[0].status").value("ONGOING"));
        setNow("2026-12-31T00:00:00+09:00");
        list().andExpect(jsonPath("$.data.items[0].status").value("ENDED"));
    }

    @Test
    @DisplayName("끝난 공지까지 10개면 더 추가할 수 없다")
    void limit() throws Exception {
        // given
        for (int i = 0; i < 10; i++) {
            add(notice("공지" + i, "2026-12-30", "2026-12-30"));
        }
        setNow("2026-12-31T00:00:00+09:00");

        // when & then
        expectConflict(send(post(URL), PINNED), "NOTICE_LIMIT_EXCEEDED");
    }

    @Test
    @DisplayName("고정은 3개까지고, 이미 고정한 공지는 그대로 고칠 수 있다")
    void pinLimit() throws Exception {
        // given
        add(PINNED);
        add(PINNED);
        long third = add(PINNED);
        long notPinned = add(notice("공지", "2026-12-30", "2026-12-31"));

        // when & then
        expectConflict(send(post(URL), PINNED), "NOTICE_PIN_LIMIT_EXCEEDED");
        expectConflict(update(notPinned, "{\"pinned\":true}"), "NOTICE_PIN_LIMIT_EXCEEDED");
        update(third, "{\"content\":\"바꿈\",\"pinned\":true}").andExpect(status().isOk());
    }

    @Test
    @DisplayName("'모든 답글에'는 끝나지 않은 공지 중 1개만 된다")
    void everyReply() throws Exception {
        // given
        String everyReply =
                """
                {"content":"공지","insertion":"EVERY_REPLY","pinned":false,
                 "startDate":"%s","endDate":"%s"}
                """;
        long first = add(everyReply.formatted("2026-12-30", "2026-12-30"));
        long other = add(notice("공지", "2026-12-30", "2027-01-31"));

        // when & then
        expectConflict(
                send(post(URL), everyReply.formatted("2027-01-10", "2027-01-20")),
                "NOTICE_EVERY_REPLY_EXISTS");
        expectConflict(
                update(other, "{\"insertion\":\"EVERY_REPLY\"}"), "NOTICE_EVERY_REPLY_EXISTS");
        update(first, "{\"content\":\"바꿈\"}").andExpect(status().isOk());

        // 끝난 공지는 세지 않지만, 다시 등록할 때는 센다
        setNow("2026-12-31T00:00:00+09:00");
        update(other, "{\"insertion\":\"EVERY_REPLY\"}").andExpect(status().isOk());
        expectConflict(
                update(first, "{\"startDate\":\"2026-12-31\",\"endDate\":\"2026-12-31\"}"),
                "NOTICE_EVERY_REPLY_EXISTS");
    }

    @Test
    @DisplayName("이미 시작한 공지는 내용이나 끝나는 날만 바꿀 수 있다")
    void updateStarted() throws Exception {
        // given
        long id = add(notice("공지", "2026-12-30", "2027-01-05"));
        setNow("2027-01-02T12:00:00+09:00");

        // when & then
        update(id, "{\"content\":\"바꿈\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value("바꿈"))
                .andExpect(jsonPath("$.data.startDate").value("2026-12-30"));
        update(id, "{\"startDate\":\"2026-12-30\",\"endDate\":\"2027-01-02\"}")
                .andExpect(status().isOk());
        expectInvalid(update(id, "{\"startDate\":\"2027-01-01\"}"), "startDate");
        expectInvalid(update(id, "{\"endDate\":\"2027-01-01\"}"), "endDate");
        expectInvalid(update(id, "{\"content\":\"가\\u0000\"}"), "content");
        list().andExpect(jsonPath("$.data.updatedAt").value("2027-01-02T12:00:00+09:00"));
    }

    @Test
    @DisplayName("끝난 공지는 날짜 두 개를 모두 보내야 다시 등록된다")
    void renew() throws Exception {
        // given
        long id = add(notice("공지", "2026-12-30", "2026-12-30"));
        setNow("2027-01-02T12:00:00+09:00");

        // when & then
        expectInvalid(update(id, "{\"content\":\"바꿈\"}"), "startDate");
        expectInvalid(update(id, "{\"endDate\":\"2027-01-05\"}"), "startDate");
        expectInvalid(update(id, "{\"startDate\":\"2027-01-02\"}"), "endDate");
        expectInvalid(
                update(id, "{\"startDate\":\"2026-12-30\",\"endDate\":\"2027-01-05\"}"),
                "startDate");
        update(id, "{\"startDate\":\"2027-01-02\",\"endDate\":\"2027-01-05\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.status").value("ONGOING"));
    }

    @Test
    @DisplayName("고정하면 날짜를 지우고, 풀 때는 날짜를 모두 보내야 한다")
    void pinAndUnpin() throws Exception {
        // given
        long id = add(notice("공지", "2026-12-30", "2026-12-31"));

        // when & then
        update(id, "{\"pinned\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startDate").isEmpty())
                .andExpect(jsonPath("$.data.endDate").isEmpty());
        expectInvalid(update(id, "{\"pinned\":false}"), "startDate");
        update(
                        id,
                        """
                        {"pinned":false,"startDate":"2026-12-31","endDate":"2026-12-31"}
                        """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"));
    }

    @Test
    @DisplayName("삭제한 공지를 다시 삭제하면 404 응답을 받는다")
    void deleteTwice() throws Exception {
        // given
        long id = add(PINNED);

        // when & then
        send(delete(URL + "/" + id), "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        expectNotFound(send(delete(URL + "/" + id), ""));
        list().andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.updatedAt").isNotEmpty());
    }

    @Test
    @DisplayName("남의 공지는 없는 공지로 답하고 바뀌지 않는다")
    void otherMember() throws Exception {
        // given
        long id = add(PINNED);
        createMember();

        // when & then
        expectNotFound(update(id, "{\"content\":\"바꿈\"}"));
        expectNotFound(send(delete(URL + "/" + id), ""));
        send(put(URL + "/order"), "{\"noticeIds\":[" + id + "]}")
                .andExpect(status().isBadRequest());
        assertThat(
                        jdbc.sql("SELECT content FROM store_notice WHERE id = ?")
                                .param(id)
                                .query(String.class)
                                .single())
                .isEqualTo("고정");
    }

    @Test
    @DisplayName("보낸 순서대로 바꾸고, 새 공지는 그 뒤에 붙는다")
    void reorder() throws Exception {
        // given
        long a = add(notice("가", "2026-12-30", "2026-12-31"));
        long b = add(notice("나", "2026-12-30", "2026-12-31"));
        long c = add(notice("다", "2026-12-30", "2026-12-31"));

        // when
        send(put(URL + "/order"), "{\"noticeIds\":[%d,%d,%d]}".formatted(c, a, b))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        long d = add(notice("라", "2026-12-30", "2026-12-31"));

        // then
        list().andExpect(jsonPath("$.data.items[*].id", contains(ids(c, a, b, d))));
    }

    @Test
    @DisplayName("순서에 빠지거나 겹친 번호가 있으면 400 응답을 받는다")
    void reorderInvalid() throws Exception {
        // given
        long a = add(PINNED);
        long b = add(PINNED);

        // when & then
        for (String noticeIds :
                List.of(
                        "[" + a + "]",
                        "[%d,%d]".formatted(a, a),
                        "[%d,%d,%d]".formatted(a, b, b))) {
            send(put(URL + "/order"), "{\"noticeIds\":" + noticeIds + "}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        }
        send(put(URL + "/order"), "{}").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("고정 공지를 동시에 추가해도 3개를 넘지 않는다")
    void concurrentCreate() throws Exception {
        // given
        CountDownLatch start = new CountDownLatch(1);

        // when
        List<Integer> statuses = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(5)) {
            List<Future<Integer>> results =
                    IntStream.range(0, 5)
                            .mapToObj(i ->
                                    executor.submit(() -> {
                                        start.await();
                                        return send(post(URL), PINNED)
                                                .andReturn()
                                                .getResponse()
                                                .getStatus();
                                    }))
                            .toList();
            start.countDown();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
        }

        // then
        assertThat(statuses).containsExactlyInAnyOrder(201, 201, 201, 409, 409);
    }

    private void createMember() {
        memberId =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        jdbc.sql("INSERT INTO store (member_id) VALUES (?)").param(memberId).update();
    }

    private void setNow(String now) {
        given(clock.instant()).willReturn(Instant.from(OffsetDateTime.parse(now)));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body)
            throws Exception {
        return mockMvc.perform(
                request.with(jwt().jwt(token -> token.subject(String.valueOf(memberId))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private ResultActions list() throws Exception {
        return send(get(URL), "");
    }

    private ResultActions update(long id, String body) throws Exception {
        return send(patch(URL + "/" + id), body);
    }

    private long add(String body) throws Exception {
        return idOf(send(post(URL), body).andExpect(status().isCreated()));
    }

    private long idOf(ResultActions result) throws Exception {
        Number id =
                JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id");
        return id.longValue();
    }

    private static String notice(String content, String startDate, String endDate) {
        return """
        {"content":"%s","insertion":"WHEN_RELATED","pinned":false,
         "startDate":"%s","endDate":"%s"}
        """
                .formatted(content, startDate, endDate);
    }

    private static Integer[] ids(long... ids) {
        return Arrays.stream(ids).mapToObj(Math::toIntExact).toArray(Integer[]::new);
    }

    private static void expectConflict(ResultActions result, String code) throws Exception {
        result.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(code));
    }

    private static void expectInvalid(ResultActions result, String field) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"))
                .andExpect(jsonPath("$.data." + field).isNotEmpty());
    }

    private static void expectNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTICE_NOT_FOUND"));
    }
}
