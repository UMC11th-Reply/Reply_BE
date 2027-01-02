package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.store.service.query.StoreQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class StoreApiTest {

    private static final String URL = "/api/v1/stores/me";
    private static final String CAFE =
            """
            {"name":"리플리 카페","category":"CAFE","reviewApps":["COUPANG_EATS","BAEMIN"]}
            """;

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private StoreQueryService storeQueryService;

    private long memberId;

    @BeforeEach
    void createMemberWithEmptyStore() {
        memberId =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        jdbc.sql("INSERT INTO store (member_id) VALUES (?)").param(memberId).update();
    }

    @Test
    @DisplayName("가게 정보를 건너뛴 회원은 빈 값을 받는다")
    void emptyStore() throws Exception {
        getStore()
                .andExpect(status().isOk())
                .andExpect(
                        data(
                                """
                                {"name":null,"category":null,"reviewApps":[],"menus":[],
                                 "contact":null,"rewardPolicy":null,"bannedWords":[],
                                 "noticeEnabled":true}
                                """));
    }

    @Test
    @DisplayName("저장한 값을 응답하고 다시 조회해도 같다")
    void saveAll() throws Exception {
        // given
        String body =
                """
                {"name":" 리플리 카페 ","category":"CAFE","reviewApps":["COUPANG_EATS","BAEMIN"],
                 "menus":["크로플","아메리카노"],"contact":"000-0000-0000",
                 "rewardPolicy":"다음 주문 때 챙겨 드려요","bannedWords":["무조건","공짜"],
                 "noticeEnabled":false}
                """;
        String saved =
                """
                {"name":"리플리 카페","category":"CAFE","reviewApps":["BAEMIN","COUPANG_EATS"],
                 "menus":["크로플","아메리카노"],"contact":"000-0000-0000",
                 "rewardPolicy":"다음 주문 때 챙겨 드려요","bannedWords":["무조건","공짜"],
                 "noticeEnabled":false}
                """;

        // when & then
        patchStore(body).andExpect(status().isOk()).andExpect(data(saved));
        patchStore(body).andExpect(status().isOk()).andExpect(data(saved));
        getStore().andExpect(data(saved));
    }

    @Test
    @DisplayName("하나만 보내면 나머지는 그대로 두고, null은 안 보낸 것과 같다")
    void partialUpdate() throws Exception {
        // given
        patchStore(CAFE);
        patchStore("{\"menus\":[\"라떼\"],\"contact\":\"02-000-0000\"}");

        // when
        patchStore("{\"noticeEnabled\":false,\"name\":null,\"menus\":null,\"contact\":null}");

        // then
        getStore()
                .andExpect(
                        data(
                                """
                                {"name":"리플리 카페","category":"CAFE",
                                 "reviewApps":["BAEMIN","COUPANG_EATS"],"menus":["라떼"],
                                 "contact":"02-000-0000","rewardPolicy":null,"bannedWords":[],
                                 "noticeEnabled":false}
                                """));
    }

    @Test
    @DisplayName("연락처와 보상 정책은 빈 문자열로, 목록은 빈 배열로 지운다")
    void clear() throws Exception {
        // given
        patchStore(CAFE);
        patchStore(
                """
                {"contact":"02-000-0000","rewardPolicy":"서비스","menus":["라떼"],"bannedWords":["공짜"]}
                """);

        // when
        patchStore(
                """
                {"contact":"","rewardPolicy":" ","menus":[],"bannedWords":[],"reviewApps":[]}
                """);

        // then
        getStore()
                .andExpect(
                        data(
                                """
                                {"name":"리플리 카페","category":"CAFE","reviewApps":[],"menus":[],
                                 "contact":null,"rewardPolicy":null,"bannedWords":[],
                                 "noticeEnabled":true}
                                """));
    }

    @Test
    @DisplayName("메뉴와 금지어의 순서를 바꾸거나 일부만 바꿔도 보낸 순서대로 저장한다")
    void reorder() throws Exception {
        // given
        patchStore("{\"menus\":[\"가\",\"나\",\"다\"],\"bannedWords\":[\"가\",\"나\",\"다\"]}");

        // when
        patchStore("{\"menus\":[\"다\",\"라\",\"가\"],\"bannedWords\":[\"다\",\"라\",\"가\"]}")
                .andExpect(status().isOk());

        // then
        getStore()
                .andExpect(jsonPath("$.data.menus", contains("다", "라", "가")))
                .andExpect(jsonPath("$.data.bannedWords", contains("다", "라", "가")));
    }

    @ParameterizedTest
    @DisplayName("이름, 업종, 앱이 서로 맞지 않으면 틀린 칸을 알려준다")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    {"name":"리플리"}                                       | category
                    {"category":"CAFE"}                                     | name
                    {"reviewApps":["BAEMIN"]}                               | reviewApps
                    {"name":"리플리","category":"HAIR","reviewApps":["BAEMIN"]} | reviewApps
                    """)
    void profileMismatch(String body, String field) throws Exception {
        patchStore(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"))
                .andExpect(jsonPath("$.data." + field).isNotEmpty());
    }

    @Test
    @DisplayName("업종만 바꿔서 맞지 않는 앱이 남으면 저장하지 않는다")
    void categoryLeavesUnsupportedApp() throws Exception {
        // given
        patchStore(CAFE);

        // when & then
        patchStore("{\"category\":\"LODGING\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.reviewApps").isNotEmpty());
        getStore().andExpect(jsonPath("$.data.category").value("CAFE"));
        patchStore("{\"category\":\"LODGING\",\"reviewApps\":[\"YEOGI\"]}")
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @DisplayName("메뉴와 금지어는 50개까지 저장하고 넘으면 409 응답을 받는다")
    @CsvSource({
        "menus, STORE_MENU_LIMIT_EXCEEDED",
        "bannedWords, STORE_BANNED_WORD_LIMIT_EXCEEDED"
    })
    void limit(String field, String code) throws Exception {
        patchStore(list(field, 50)).andExpect(status().isOk());
        patchStore(list(field, 51))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(code));
        getStore().andExpect(jsonPath("$.data." + field + ".length()").value(50));
    }

    @ParameterizedTest
    @DisplayName("앞뒤 공백만 다른 이름도 중복으로 본다")
    @CsvSource({"menus, STORE_MENU_DUPLICATED", "bannedWords, STORE_BANNED_WORD_DUPLICATED"})
    void duplicated(String field, String code) throws Exception {
        patchStore("{\"" + field + "\":[\"라떼\",\" 라떼 \"]}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(code));
    }

    @Test
    @DisplayName("같은 저장 요청이 동시에 와도 모두 성공하고 한 번만 저장된다")
    void concurrentUpdate() throws Exception {
        // given
        String body = list("menus", 20);
        CountDownLatch start = new CountDownLatch(1);

        // when
        try (var executor = Executors.newFixedThreadPool(4)) {
            List<Future<Integer>> results =
                    IntStream.range(0, 4)
                            .mapToObj(i ->
                                    executor.submit(() -> {
                                        start.await();
                                        return patchStore(body)
                                                .andReturn()
                                                .getResponse()
                                                .getStatus();
                                    }))
                            .toList();
            start.countDown();

            // then
            for (Future<Integer> result : results) {
                assertThat(result.get()).isEqualTo(200);
            }
        }
        getStore().andExpect(jsonPath("$.data.menus.length()").value(20));
    }

    @Test
    @DisplayName("다른 회원의 가게는 바뀌지 않는다")
    void otherMember() throws Exception {
        // given
        long otherMemberId = memberId;
        createMemberWithEmptyStore();

        // when
        patchStore(CAFE).andExpect(status().isOk());

        // then
        getStore().andExpect(jsonPath("$.data.name").isNotEmpty());
        memberId = otherMemberId;
        getStore().andExpect(jsonPath("$.data.name").isEmpty());
    }

    @ParameterizedTest
    @DisplayName("탈퇴한 회원의 토큰이면 401 응답을 받는다")
    @ValueSource(strings = {"GET", "PATCH"})
    void withdrawnMember(String method) throws Exception {
        // given
        jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();

        // when & then
        (method.equals("GET") ? getStore() : patchStore(CAFE))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("회원 번호로 가게 번호를 찾고, 가게가 없으면 401 오류를 낸다")
    void storeId() {
        // given
        long storeId =
                jdbc.sql("SELECT id FROM store WHERE member_id = ?")
                        .param(memberId)
                        .query(Long.class)
                        .single();

        // when & then
        assertThat(storeQueryService.getStoreId(memberId)).isEqualTo(storeId);

        jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();
        assertThatThrownBy(() -> storeQueryService.getStoreId(memberId))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.UNAUTHORIZED));
    }

    private ResultActions getStore() throws Exception {
        return mockMvc.perform(
                get(URL).with(jwt().jwt(token -> token.subject(String.valueOf(memberId)))));
    }

    private ResultActions patchStore(String body) throws Exception {
        return mockMvc.perform(
                patch(URL)
                        .with(jwt().jwt(token -> token.subject(String.valueOf(memberId))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private static ResultMatcher data(String expected) {
        return content()
                .json(
                        """
                        {"success":true,"code":"SUCCESS","message":"요청에 성공했습니다.","data":%s}
                        """
                                .formatted(expected),
                        JsonCompareMode.STRICT);
    }

    private static String list(String field, int size) {
        return IntStream.range(0, size)
                .mapToObj(i -> "\"항목" + i + "\"")
                .collect(Collectors.joining(",", "{\"" + field + "\":[", "]}"));
    }
}
