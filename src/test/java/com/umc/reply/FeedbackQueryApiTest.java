package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.umc.reply.global.external.storage.StorageClient;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class FeedbackQueryApiTest {

    private static final String URL = "/api/v1/feedbacks";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @MockitoBean private StorageClient storageClient;

    private long memberId;

    @BeforeEach
    void setUp() {
        memberId = createMember();
    }

    @Test
    @DisplayName("로그인하지 않으면 내 문의를 볼 수 없다")
    void unauthorized() throws Exception {
        for (String url : List.of(URL, URL + "/1")) {
            mockMvc.perform(get(url))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        }
    }

    @Test
    @DisplayName("문의가 없으면 빈 목록을 받는다")
    void empty() throws Exception {
        expectData(find(URL), "{\"totalCount\":0,\"items\":[],\"nextCursor\":null}");
    }

    @Test
    @DisplayName("내 문의만 최신순으로 본다")
    void list() throws Exception {
        // given
        long awkward = addAwkward("2026-12-20T10:00:00+09:00");
        long bug = addBug("2026-12-28T14:06:00+09:00");
        answer(awkward);
        long me = memberId;
        memberId = createMember();
        addBug("2026-12-29T00:00:00+09:00");
        memberId = me;

        // when & then
        expectData(
                find(URL),
                """
                {"totalCount":2,"nextCursor":null,"items":[
                  {"id":%d,"type":"BUG","status":"RECEIVED","title":"설정 화면 오류","reason":null,
                   "createdAt":"2026-12-28T14:06:00+09:00"},
                  {"id":%d,"type":"AWKWARD","status":"ANSWERED","title":null,"reason":"STIFF",
                   "createdAt":"2026-12-20T10:00:00+09:00"}]}
                """
                        .formatted(bug, awkward));
    }

    @Test
    @DisplayName("접수 시각이 같아도 페이지 사이에 빠지거나 겹치지 않는다")
    void paging() throws Exception {
        // given
        List<Long> ids = new ArrayList<>();
        ids.add(addAwkward("2026-12-28T14:06:00.123455+09:00"));
        for (int i = 0; i < 4; i++) {
            ids.add(addAwkward("2026-12-28T14:06:00.123456+09:00"));
        }

        // when
        List<Long> found = new ArrayList<>();
        List<Integer> pageSizes = new ArrayList<>();
        String cursor = null;
        do {
            var request = get(URL).param("size", "2");
            ResultActions result =
                    mockMvc.perform(
                            (cursor == null ? request : request.param("cursor", cursor))
                                    .with(login()));
            result.andExpect(jsonPath("$.data.totalCount").value(5));
            List<Number> page = read(result, "$.data.items[*].id");
            page.forEach(id -> found.add(id.longValue()));
            pageSizes.add(page.size());
            cursor = read(result, "$.data.nextCursor");
        } while (cursor != null);

        // then
        assertThat(found).containsExactlyElementsOf(ids.reversed());
        assertThat(pageSizes).containsExactly(2, 2, 1);
    }

    @Test
    @DisplayName("다음 페이지를 보기 전에 새 문의가 와도 목록이 밀리지 않는다")
    void pagingWithNewFeedback() throws Exception {
        // given
        long first = addAwkward("2026-12-27T00:00:00+09:00");
        addAwkward("2026-12-28T00:00:00+09:00");
        String cursor = read(find(URL + "?size=1"), "$.data.nextCursor");

        // when
        addAwkward("2026-12-29T00:00:00+09:00");

        // then
        find(URL + "?size=1&cursor=" + cursor)
                .andExpect(jsonPath("$.data.items[*].id", contains((int) first)))
                .andExpect(jsonPath("$.data.nextCursor").isEmpty());
    }

    @Test
    @DisplayName("기본은 20건이고, 많이 달라고 해도 100건까지만 준다")
    void pageSize() throws Exception {
        for (int i = 0; i < 101; i++) {
            addAwkward("2026-12-28T00:00:00+09:00");
        }

        find(URL).andExpect(jsonPath("$.data.items", hasSize(20)));
        find(URL + "?size=" + Integer.MAX_VALUE)
                .andExpect(jsonPath("$.data.items", hasSize(100)))
                .andExpect(jsonPath("$.data.nextCursor").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"?size=0", "?size=-1", "?size=a", "?cursor=!", "?cursor=YWJj", "/0", "/a"})
    @DisplayName("크기, 커서, 문의 번호가 올바르지 않으면 400 응답을 받는다")
    void invalidInput(String path) throws Exception {
        find(URL + path)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @Test
    @DisplayName("답변이 달린 버그 신고를 사진 순서까지 자세히 본다")
    void detail() throws Exception {
        // given
        long id = addBug("2026-12-28T14:06:00+09:00");
        String first = addImage(id, 1);
        String second = addImage(id, 2);
        answer(id);
        given(storageClient.presignDownload(anyString(), eq(Duration.ofMinutes(10))))
                .willAnswer(call -> "https://storage.example/" + call.getArgument(0));

        // when & then
        expectData(
                find(URL + "/" + id),
                """
                {"id":%d,"type":"BUG","status":"ANSWERED","title":"설정 화면 오류",
                 "content":"두 번 열립니다.","reproduction":"YES","reason":null,
                 "appVersion":"1.0.0","device":"iPhone 16e",
                 "images":["https://storage.example/%s","https://storage.example/%s"],
                 "createdAt":"2026-12-28T14:06:00+09:00",
                 "answer":{"content":"고칠게요.","answeredAt":"2026-12-29T10:00:00+09:00"}}
                """
                        .formatted(id, first, second));
    }

    @Test
    @DisplayName("사유만 보낸 문의는 답변 전에 빈 값을 null로 받는다")
    void detailWithoutAnswer() throws Exception {
        long id = addAwkward("2026-12-28T14:06:00+09:00");

        expectData(
                find(URL + "/" + id),
                """
                {"id":%d,"type":"AWKWARD","status":"RECEIVED","title":null,"content":null,
                 "reproduction":null,"reason":"STIFF","appVersion":null,"device":null,"images":[],
                 "createdAt":"2026-12-28T14:06:00+09:00","answer":null}
                """
                        .formatted(id));
    }

    @Test
    @DisplayName("남의 문의와 없는 문의는 똑같이 404로 답한다")
    void notMine() throws Exception {
        long id = addBug("2026-12-28T14:06:00+09:00");
        memberId = createMember();

        for (long feedbackId : List.of(id, Long.MAX_VALUE)) {
            find(URL + "/" + feedbackId)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("FEEDBACK_NOT_FOUND"));
        }
    }

    private long createMember() {
        return jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                .query(Long.class)
                .single();
    }

    private long addBug(String createdAt) {
        return jdbc.sql(
                        """
                        INSERT INTO feedback (member_id, request_key, type, title, content,
                            reproduction, app_version, device, created_at)
                        VALUES (?, gen_random_uuid(), 'BUG', '설정 화면 오류', '두 번 열립니다.',
                            'YES', '1.0.0', 'iPhone 16e', ?)
                        RETURNING id
                        """)
                .params(memberId, OffsetDateTime.parse(createdAt))
                .query(Long.class)
                .single();
    }

    private long addAwkward(String createdAt) {
        return jdbc.sql(
                        """
                        INSERT INTO feedback (member_id, request_key, type, reason, created_at)
                        VALUES (?, gen_random_uuid(), 'AWKWARD', 'STIFF', ?)
                        RETURNING id
                        """)
                .params(memberId, OffsetDateTime.parse(createdAt))
                .query(Long.class)
                .single();
    }

    private String addImage(long feedbackId, int position) {
        String key = "feedback/" + memberId + "/" + UUID.randomUUID() + ".png";
        jdbc.sql("INSERT INTO feedback_image (feedback_id, position, object_key) VALUES (?, ?, ?)")
                .params(feedbackId, position, key)
                .update();
        return key;
    }

    private void answer(long id) {
        jdbc.sql(
                        "UPDATE feedback SET status = 'ANSWERED', answer = '고칠게요.', answered_at = ? WHERE id = ?")
                .params(OffsetDateTime.parse("2026-12-29T10:00:00+09:00"), id)
                .update();
    }

    private ResultActions find(String url) throws Exception {
        return mockMvc.perform(get(url).with(login()));
    }

    private RequestPostProcessor login() {
        return jwt().jwt(token -> token.subject(String.valueOf(memberId)));
    }

    private static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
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
