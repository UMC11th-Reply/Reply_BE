package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.umc.reply.global.external.storage.PresignedUpload;
import com.umc.reply.global.external.storage.StorageClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import java.util.stream.Stream;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class FeedbackApiTest {

    private static final String URL = "/api/v1/feedbacks";
    private static final String UPLOAD_URL = URL + "/images/presigned-url";
    private static final String AWKWARD = "{\"type\":\"AWKWARD\",\"reason\":\"STIFF\"}";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @MockitoBean private StorageClient storageClient;
    @MockitoBean private Clock clock;

    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        given(clock.instant()).willReturn(time("2026-12-28T14:06:00+09:00"));
        given(storageClient.exists(anyString())).willReturn(true);
        memberId = createMember();
    }

    @Test
    @DisplayName("로그인하지 않으면 문의를 보낼 수 없다")
    void unauthorized() throws Exception {
        for (String url : List.of(URL, UPLOAD_URL)) {
            mockMvc.perform(post(url))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        }
    }

    @ParameterizedTest
    @CsvSource({"image/jpeg, jpg", "image/png, png", "image/heic, heic"})
    @DisplayName("사진 형식에 맞는 새 키와 업로드 주소를 받는다")
    void uploadUrl(String contentType, String extension) throws Exception {
        // given
        given(
                        storageClient.presignUpload(
                                startsWith("feedback/" + memberId + "/"),
                                eq(contentType),
                                eq(10_485_760L),
                                eq(Duration.ofMinutes(10))))
                .willReturn(
                        new PresignedUpload(
                                "https://storage.example/signed",
                                time("2026-12-28T14:16:00+09:00")));
        String body = "{\"contentType\":\"%s\",\"sizeBytes\":10485760}".formatted(contentType);

        // when
        ResultActions result = send(post(UPLOAD_URL), body);

        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uploadUrl").value("https://storage.example/signed"))
                .andExpect(jsonPath("$.data.expiresAt").value("2026-12-28T14:16:00+09:00"));
        String first = read(result, "$.data.imageKey");
        assertThat(first).endsWith("." + extension);
        assertThat(first)
                .isNotEqualTo(this.<String>read(send(post(UPLOAD_URL), body), "$.data.imageKey"));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "{\"contentType\":\"image/gif\",\"sizeBytes\":1} | FEEDBACK_IMAGE_INVALID",
                "{\"contentType\":\"image/png\",\"sizeBytes\":10485761} | FEEDBACK_IMAGE_INVALID",
                "{\"contentType\":\"image/png\",\"sizeBytes\":0} | COMMON_INVALID_INPUT",
                "{\"contentType\":\"image/png\",\"sizeBytes\":12.5} | COMMON_INVALID_INPUT",
                "{\"contentType\":\"image/png\"} | COMMON_INVALID_INPUT",
                "{\"sizeBytes\":1} | COMMON_INVALID_INPUT"
            })
    @DisplayName("사진 형식이나 크기가 맞지 않으면 업로드 주소를 주지 않는다")
    void uploadUrlInvalid(String body, String code) throws Exception {
        expectBadRequest(send(post(UPLOAD_URL), body), code);
    }

    @Test
    @DisplayName("버그 신고를 사진 순서까지 저장하고 접수 결과를 받는다")
    void createBug() throws Exception {
        // given
        String first = imageKey(memberId);
        String second = imageKey(memberId);

        // when
        ResultActions result = create(UUID.randomUUID(), bug(second, first));

        // then
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-28T14:06:00+09:00"));
        long id = this.<Number>read(result, "$.data.id").longValue();
        assertThat(
                        jdbc.sql(
                                        "SELECT object_key FROM feedback_image WHERE feedback_id = ? ORDER BY position")
                                .param(id)
                                .query(String.class)
                                .list())
                .containsExactly(second, first);
        assertThat(
                        jdbc.sql(
                                        "SELECT type, title, content, reproduction, reason, app_version, device FROM feedback WHERE id = ?")
                                .param(id)
                                .query()
                                .singleRow()
                                .values())
                .containsExactly(
                        "BUG",
                        "설정 화면 오류",
                        "두 번 열립니다.",
                        "YES",
                        null,
                        "1.0.0",
                        "iPhone 16e · iOS 18.6");
    }

    @Test
    @DisplayName("답글이 어색해요는 사유만으로 보낼 수 있고, 공백뿐인 글은 안 보낸 것으로 본다")
    void createAwkward() throws Exception {
        create(UUID.randomUUID(), AWKWARD).andExpect(status().isCreated());
        create(
                        UUID.randomUUID(),
                        """
                        {"type":"AWKWARD","title":" ","content":"\\u00a0\\n","reason":"OTHER","imageKeys":null}
                        """)
                .andExpect(status().isCreated());

        assertThat(
                        jdbc.sql(
                                        "SELECT count(*) FROM feedback WHERE member_id = ? AND title IS NULL AND content IS NULL")
                                .param(memberId)
                                .query(Long.class)
                                .single())
                .isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"INQUIRY", "SUGGESTION", "PRAISE"})
    @DisplayName("다른 문의 유형은 제목과 내용으로 보낸다")
    void createOthers(String type) throws Exception {
        create(
                        UUID.randomUUID(),
                        "{\"type\":\"%s\",\"title\":\"%s\",\"content\":\"%s\"}"
                                .formatted(
                                        type, "\\u00a0" + "😀".repeat(40) + " ", "가".repeat(2000)))
                .andExpect(status().isCreated());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "{} | type",
                "{\"type\":\"INQUIRY\",\"content\":\"내용\"} | title",
                "{\"type\":\"INQUIRY\",\"title\":\"제목\",\"content\":\" \\n\"} | content",
                "{\"type\":\"BUG\",\"title\":\"제목\",\"content\":\"내용\"} | reproduction",
                "{\"type\":\"PRAISE\",\"title\":\"제목\",\"content\":\"내용\",\"reproduction\":\"NO\"} | reproduction",
                "{\"type\":\"AWKWARD\"} | reason",
                "{\"type\":\"PRAISE\",\"title\":\"제목\",\"content\":\"내용\",\"reason\":\"LONG\"} | reason",
                "{\"type\":\"INQUIRY\",\"title\":\"제\\u0000목\",\"content\":\"내용\"} | title",
                "{\"type\":\"INQUIRY\",\"title\":\"\\ude00제목\",\"content\":\"내용\"} | title",
                "{\"type\":\"INQUIRY\",\"title\":\"제목\",\"content\":\"문의\\ud83d\"} | content",
                "{\"type\":\"INQUIRY\",\"title\":\"\\u001c\",\"content\":\"내용\"} | title",
                "{\"type\":\"INQUIRY\",\"title\":\"제목\",\"content\":\"\\u001f\\u0085\"} | content"
            })
    @DisplayName("유형에 맞지 않는 값이면 틀린 칸을 알려 준다")
    void invalidFields(String body, String field) throws Exception {
        expectBadRequest(create(UUID.randomUUID(), body), "COMMON_INVALID_INPUT")
                .andExpect(jsonPath("$.data." + field).isNotEmpty());
    }

    @Test
    @DisplayName("글자 수를 넘기면 틀린 칸을 알려 준다")
    void tooLong() throws Exception {
        expectBadRequest(
                        create(
                                UUID.randomUUID(),
                                """
                                {"type":"BUG","title":"%s","content":"%s","reproduction":"NO",
                                 "appVersion":"%s","device":"%s"}
                                """
                                        .formatted(
                                                "가".repeat(41),
                                                "가".repeat(2001),
                                                "1".repeat(21),
                                                "a".repeat(101))),
                        "COMMON_INVALID_INPUT")
                .andExpect(jsonPath("$.data.length()").value(4));
    }

    @Test
    @DisplayName("Idempotency-Key가 없거나 UUID가 아니면 400 응답을 받는다")
    void invalidRequestKey() throws Exception {
        expectBadRequest(send(post(URL), AWKWARD), "COMMON_INVALID_INPUT");
        expectBadRequest(
                send(post(URL).header("Idempotency-Key", "abc"), AWKWARD), "COMMON_INVALID_INPUT");
    }

    @Test
    @DisplayName("첨부할 수 없는 사진이면 문의를 저장하지 않는다")
    void invalidImages() throws Exception {
        // given
        String key = imageKey(memberId);
        String missing = imageKey(memberId);
        given(storageClient.exists(missing)).willReturn(false);
        String notBug =
                "{\"type\":\"INQUIRY\",\"title\":\"제목\",\"content\":\"내용\",\"imageKeys\":[\"%s\"]}"
                        .formatted(key);

        // when & then
        for (String body :
                List.of(
                        notBug,
                        bug(imageKey(createMember())),
                        bug("feedback/" + memberId + "/../1/a.png"),
                        bug(key, key),
                        bug(key, imageKey(memberId), imageKey(memberId), imageKey(memberId)),
                        bug(key, missing))) {
            expectBadRequest(create(UUID.randomUUID(), body), "FEEDBACK_IMAGE_INVALID");
        }
        assertThat(count()).isZero();
    }

    @Test
    @DisplayName("다른 문의에 쓴 사진은 다시 쓸 수 없고, 그 문의는 저장하지 않는다")
    void usedImage() throws Exception {
        // given
        String used = imageKey(memberId);
        create(UUID.randomUUID(), bug(used)).andExpect(status().isCreated());

        // when & then
        expectBadRequest(
                create(UUID.randomUUID(), bug(imageKey(memberId), used)), "FEEDBACK_IMAGE_INVALID");
        assertThat(count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 키로 다시 보내면 사진이 지워졌어도 처음 접수한 결과를 받는다")
    void sameRequest() throws Exception {
        // given
        UUID requestKey = UUID.randomUUID();
        String body = bug(imageKey(memberId));
        Number id = read(create(requestKey, body), "$.data.id");
        given(storageClient.exists(anyString())).willReturn(false);
        given(clock.instant()).willReturn(time("2026-12-28T15:00:00+09:00"));

        // when & then
        create(requestKey, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-28T14:06:00+09:00"));
        assertThat(count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 키로 내용이나 사진을 바꿔 보내면 409 응답을 받는다")
    void differentRequest() throws Exception {
        // given
        UUID requestKey = UUID.randomUUID();
        String first = imageKey(memberId);
        String second = imageKey(memberId);
        create(requestKey, bug(first, second)).andExpect(status().isCreated());

        // when & then
        for (String body :
                List.of(
                        AWKWARD,
                        bug(first),
                        bug(second, first),
                        bug(first, second).replace("YES", "NO"),
                        bug(first, second).replace("1.0.0", "1.0.1"))) {
            create(requestKey, body)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("COMMON_DUPLICATE_REQUEST"));
        }
        assertThat(count()).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 회원이 같은 키를 써도 각각 접수한다")
    void sameKeyOfOtherMember() throws Exception {
        UUID requestKey = UUID.randomUUID();
        Number id = read(create(requestKey, AWKWARD), "$.data.id");

        memberId = createMember();
        assertThat(this.<Number>read(create(requestKey, AWKWARD), "$.data.id")).isNotEqualTo(id);
    }

    @Test
    @DisplayName("같은 요청이 동시에 와도 한 건만 저장하고 모두 같은 결과를 받는다")
    void concurrentCreate() throws Exception {
        // given
        UUID requestKey = UUID.randomUUID();
        String body = bug(imageKey(memberId));
        CountDownLatch start = new CountDownLatch(1);

        // when
        Set<Number> ids = new HashSet<>();
        try (var executor = Executors.newFixedThreadPool(5)) {
            List<Future<Number>> results =
                    IntStream.range(0, 5)
                            .mapToObj(i ->
                                    executor.submit(() -> {
                                        start.await();
                                        return this.<Number>read(
                                                create(requestKey, body)
                                                        .andExpect(status().isCreated()),
                                                "$.data.id");
                                    }))
                            .toList();
            start.countDown();
            for (Future<Number> result : results) {
                ids.add(result.get());
            }
        }

        // then
        assertThat(ids).hasSize(1);
        assertThat(count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 사진들을 순서만 바꿔 동시에 보내면 한 건만 접수하고 나머지는 400 응답을 받는다")
    void concurrentImages() throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 20; round++) {
                // given
                String first = imageKey(memberId);
                String second = imageKey(memberId);
                CountDownLatch start = new CountDownLatch(1);

                // when
                List<Future<Integer>> results =
                        Stream.of(bug(first, second), bug(second, first))
                                .map(body ->
                                        executor.submit(() -> {
                                            start.await();
                                            return create(UUID.randomUUID(), body)
                                                    .andReturn()
                                                    .getResponse()
                                                    .getStatus();
                                        }))
                                .toList();
                start.countDown();

                // then
                assertThat(List.of(results.get(0).get(), results.get(1).get()))
                        .containsExactlyInAnyOrder(201, 400);
            }
        }
    }

    @Test
    @DisplayName("탈퇴한 회원의 토큰이면 401 응답을 받는다")
    void unknownMember() throws Exception {
        memberId = Long.MAX_VALUE;

        create(UUID.randomUUID(), AWKWARD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    private long createMember() {
        return jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                .query(Long.class)
                .single();
    }

    private long count() {
        return jdbc.sql("SELECT count(*) FROM feedback WHERE member_id = ?")
                .param(memberId)
                .query(Long.class)
                .single();
    }

    private ResultActions create(UUID requestKey, String body) throws Exception {
        return send(post(URL).header("Idempotency-Key", requestKey), body);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body)
            throws Exception {
        return mockMvc.perform(
                request.with(jwt().jwt(token -> token.subject(String.valueOf(memberId))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    private static Instant time(String value) {
        return OffsetDateTime.parse(value).toInstant();
    }

    private static String imageKey(long memberId) {
        return "feedback/" + memberId + "/" + UUID.randomUUID() + ".png";
    }

    private static String bug(String... imageKeys) {
        return """
        {"type":"BUG","title":" 설정 화면 오류 ","content":"두 번 열립니다.","reproduction":"YES",
         "appVersion":"1.0.0","device":"iPhone 16e · iOS 18.6","imageKeys":["%s"]}
        """
                .formatted(String.join("\",\"", imageKeys));
    }

    private static ResultActions expectBadRequest(ResultActions result, String code)
            throws Exception {
        return result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(code));
    }
}
