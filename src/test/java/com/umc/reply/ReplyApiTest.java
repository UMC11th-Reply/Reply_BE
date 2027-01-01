package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.umc.reply.domain.reply.dto.request.ReplySaveRequest;
import com.umc.reply.domain.reply.dto.response.ReplySaveResponse;
import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.domain.reply.enums.ReviewSituation;
import com.umc.reply.domain.reply.repository.ReplyRepository;
import com.umc.reply.domain.reply.service.command.ReplyCommandService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReplyApiTest {

    private static final String URL = "/api/v1/replies";
    private static final String REVIEW = "포장이 아쉬웠어요. 010-0000-0000";
    private static final String CONTENT = "불편을 드려 죄송합니다. ";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private ReplyCommandService replyCommandService;
    @Autowired private ReplyRepository replyRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    private long memberId;
    private long generationId;
    private UUID key;

    @BeforeEach
    void setUp() {
        memberId = createMember();
        generationId = createGeneration(memberId);
        key = UUID.randomUUID();
    }

    @Test
    @DisplayName("리뷰의 개인정보를 지우고 답글과 원인을 저장한다")
    void save() throws Exception {
        // given
        Instant before = Instant.now().minusSeconds(1);

        // when
        String data = bodyOf(save(body()).andExpect(status().isCreated()));

        // then
        long id = idOf(data);
        Map<String, Object> saved = reply(id);
        assertThat(saved)
                .containsEntry("store_id", storeId(memberId))
                .containsEntry("generation_id", generationId)
                .containsEntry("request_key", key)
                .containsEntry("review", "포장이 아쉬웠어요.")
                .containsEntry("content", CONTENT)
                .containsEntry("rating", 3)
                .containsEntry("situation", "COMPLAINT")
                .containsEntry("urgent", true);
        assertThat(causes(id)).containsExactly("DELAY", "PACKAGING");

        String createdAt = JsonPath.read(data, "$.data.createdAt");
        assertThat(createdAt).matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\+09:00");
        assertThat(OffsetDateTime.parse(createdAt).toInstant()).isBetween(before, Instant.now());
    }

    @Test
    @DisplayName("리뷰 없이 다듬은 답글은 리뷰, 별점, 상황, 원인 없이 저장한다")
    void saveWithoutReview() throws Exception {
        // when
        String data = bodyOf(save(bodyWithoutReview()).andExpect(status().isCreated()));

        // then
        long id = idOf(data);
        assertThat(reply(id))
                .containsEntry("review", null)
                .containsEntry("rating", null)
                .containsEntry("situation", null)
                .containsEntry("urgent", false);
        assertThat(causes(id)).isEmpty();
    }

    @Test
    @DisplayName("같은 키와 같은 내용으로 다시 보내면 처음 저장한 결과를 돌려준다")
    void retry() throws Exception {
        // given
        String first = bodyOf(save(body()));
        String reordered = body().replace("\"PACKAGING\",\"DELAY\"", "\"DELAY\",\"PACKAGING\"");

        // when & then
        for (String body : List.of(body(), reordered)) {
            String retried = bodyOf(save(body).andExpect(status().isCreated()));
            assertThat(retried).isEqualTo(first);
        }
        assertThat(replyCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @DisplayName("같은 키로 다른 내용을 보내면 409 응답을 받고 처음 저장한 답글은 그대로다")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    포장이 아쉬웠어요.       | 포장이 별로예요.
                    죄송합니다.             | 감사합니다.
                    "rating":3             | "rating":null
                    COMPLAINT              | SEVERE
                    "PACKAGING","DELAY"    | "PACKAGING"
                    "urgent":true          | "urgent":false
                    """)
    void differentContent(String original, String changed) throws Exception {
        // given
        String data = bodyOf(save(body()));
        long id = idOf(data);
        Map<String, Object> saved = reply(id);

        // when & then
        save(body().replace(original, changed))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMON_DUPLICATE_REQUEST"));
        assertThat(replyCount()).isEqualTo(1);
        assertThat(reply(id)).isEqualTo(saved);
        assertThat(causes(id)).containsExactly("DELAY", "PACKAGING");
    }

    @Test
    @DisplayName("같은 키로 다른 생성 기록을 보내면 409 응답을 받는다")
    void differentGeneration() throws Exception {
        // given
        save(body()).andExpect(status().isCreated());
        generationId = createGeneration(memberId);

        // when & then
        save(body())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMON_DUPLICATE_REQUEST"));
    }

    @Test
    @DisplayName("저장한 뒤 생성 기록이 지워져도 다시 보내면 처음 저장한 결과를 돌려준다")
    void retryAfterGenerationDeleted() throws Exception {
        // given
        String first = bodyOf(save(body()));
        jdbc.sql("DELETE FROM generation WHERE id = ?").param(generationId).update();

        // when
        String retried = bodyOf(save(body()).andExpect(status().isCreated()));

        // then
        assertThat(retried).isEqualTo(first);
    }

    @Test
    @DisplayName("키가 다르면 같은 내용도 따로 저장하고, 다른 회원은 같은 키를 쓸 수 있다")
    void separateReplies() throws Exception {
        // given
        save(body()).andExpect(status().isCreated());
        UUID firstKey = key;

        // when
        key = UUID.randomUUID();
        save(body()).andExpect(status().isCreated());
        assertThat(replyCount()).isEqualTo(2);

        memberId = createMember();
        generationId = createGeneration(memberId);
        key = firstKey;
        save(body()).andExpect(status().isCreated());

        // then
        assertThat(replyCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("없는 생성 기록과 다른 회원의 생성 기록은 똑같이 404로 답한다")
    void generationNotFound() throws Exception {
        // given
        long othersGeneration = createGeneration(createMember());

        // when
        generationId = Long.MAX_VALUE;
        String missing = bodyOf(save(body()).andExpect(status().isNotFound()));
        generationId = othersGeneration;
        String others = bodyOf(save(body()).andExpect(status().isNotFound()));

        // then
        assertThat(JsonPath.<String>read(missing, "$.code")).isEqualTo("GENERATION_NOT_FOUND");
        assertThat(others).isEqualTo(missing);
        assertThat(replyCount()).isZero();
    }

    @ParameterizedTest
    @DisplayName("생성 중이거나 실패한 기록으로 처음 저장하면 없는 기록과 똑같이 404로 답한다")
    @ValueSource(strings = {"REQUESTED", "FAILED"})
    void generationNotSucceeded(String generationStatus) throws Exception {
        // given
        long notSucceeded = generationId;
        changeGenerationStatus(generationStatus);

        // when
        String response = bodyOf(save(body()).andExpect(status().isNotFound()));
        generationId = Long.MAX_VALUE;
        String missing = bodyOf(save(body()).andExpect(status().isNotFound()));

        // then
        assertThat(JsonPath.<String>read(response, "$.code")).isEqualTo("GENERATION_NOT_FOUND");
        assertThat(response).isEqualTo(missing);
        assertThat(replyCount()).isZero();

        // 404로 답한 키는 남지 않아 생성에 성공한 뒤 그대로 쓸 수 있다.
        generationId = notSucceeded;
        changeGenerationStatus("SUCCEEDED");
        save(body()).andExpect(status().isCreated());
        assertThat(replyCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @DisplayName("이미 저장한 답글은 생성 기록의 상태와 관계없이 재시도에는 처음 결과를, 다른 내용에는 409를 돌려준다")
    @ValueSource(strings = {"REQUESTED", "FAILED"})
    void retryIgnoresGenerationStatus(String generationStatus) throws Exception {
        // given
        String first = bodyOf(save(body()).andExpect(status().isCreated()));
        changeGenerationStatus(generationStatus);

        // when & then
        assertThat(bodyOf(save(body()).andExpect(status().isCreated()))).isEqualTo(first);
        save(body().replace("죄송합니다", "감사합니다"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMON_DUPLICATE_REQUEST"));
        assertThat(replyCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("탈퇴한 회원의 토큰이면 401 응답을 받는다")
    void withdrawnMember() throws Exception {
        // given
        jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();

        // when & then
        save(body())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("원인을 저장하다 실패하면 답글과 로그를 남기지 않고, 같은 키로 다시 저장할 수 있다")
    void rollback(CapturedOutput output) throws Exception {
        // given
        jdbc.sql(
                        "ALTER TABLE reply_cause ADD CONSTRAINT fail_delay CHECK (cause <> 'DELAY') NOT VALID")
                .update();

        // when & then
        try {
            save(body())
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("COMMON_INTERNAL_ERROR"));
        } finally {
            jdbc.sql("ALTER TABLE reply_cause DROP CONSTRAINT fail_delay").update();
        }
        assertThat(replyCount()).isZero();
        assertThat(output.getAll()).contains("fail_delay").doesNotContain("포장이 아쉬웠어요", "죄송합니다");

        long id = idOf(bodyOf(save(body()).andExpect(status().isCreated())));
        assertThat(replyCount()).isEqualTo(1);
        assertThat(causes(id)).containsExactly("DELAY", "PACKAGING");
    }

    @Test
    @DisplayName("같은 요청이 동시에 와도 한 건만 저장하고 모두 같은 결과를 받는다")
    void concurrentSameRequest() throws Exception {
        // given
        ReplySaveRequest request = request(CONTENT, List.of(ReviewCause.DELAY));

        // when
        List<Optional<ReplySaveResponse>> responses = saveTogether(8, i -> request);

        // then
        assertThat(responses).doesNotContain(Optional.empty()).hasSize(8);
        assertThat(Set.copyOf(responses)).hasSize(1);
        assertThat(replyCount()).isEqualTo(1);
        assertThat(causes(responses.getFirst().orElseThrow().id())).containsExactly("DELAY");
    }

    @Test
    @DisplayName("같은 키로 다른 내용이 동시에 오면 하나만 저장하고 나머지는 409로 답한다")
    void concurrentDifferentContent() throws Exception {
        // when
        List<Optional<ReplySaveResponse>> responses =
                saveTogether(8, i -> request(CONTENT + i, List.of(ReviewCause.DELAY)));

        // then
        assertThat(responses).filteredOn(Optional::isPresent).hasSize(1);
        assertThat(replyCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @DisplayName("같은 요청을 저장하는 중이면 기다렸다가, 저장되면 그 결과를 쓰고 취소되면 직접 저장한다")
    @ValueSource(booleans = {true, false})
    void waitForFirstRequest(boolean committed) throws Exception {
        // given
        ReplySaveRequest request = request(CONTENT, List.of(ReviewCause.DELAY));

        try (var executor = Executors.newSingleThreadExecutor()) {
            // when
            List<Future<ReplySaveResponse>> second = new ArrayList<>();
            ReplySaveResponse first =
                    transactionTemplate.execute(status -> {
                        ReplySaveResponse saved = replyCommandService.save(memberId, key, request);
                        second.add(
                                executor.submit(
                                        () -> replyCommandService.save(memberId, key, request)));
                        awaitBlockedInsert();
                        if (!committed) {
                            status.setRollbackOnly();
                        }
                        return saved;
                    });
            ReplySaveResponse response = second.getFirst().get();

            // then
            assertThat(response.id() == first.id()).isEqualTo(committed);
            assertThat(replyCount()).isEqualTo(1);
            assertThat(causes(response.id())).containsExactly("DELAY");
        }
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("저장, 재시도, 중복 오류에서 리뷰와 답글을 로그에 남기지 않는다")
    void noLog(CapturedOutput output) throws Exception {
        // when
        save(body()).andExpect(status().isCreated());
        save(body()).andExpect(status().isCreated());
        save(body().replace("죄송합니다", "감사합니다")).andExpect(status().isConflict());

        // then
        assertThat(output.getAll()).doesNotContain("포장이 아쉬웠어요", "010-0000-0000", "죄송합니다", "감사합니다");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("DB 제약에 걸려도 저장하려던 리뷰와 답글을 로그에 남기지 않는다")
    void noLogOnConstraintViolation(CapturedOutput output) {
        // given
        String tooLongReview = "포장이 아쉬웠어요. ".repeat(100);
        long storeId = storeId(memberId);

        // when
        assertThatThrownBy(() ->
                        transactionTemplate.executeWithoutResult(status ->
                                replyRepository.insertIfAbsent(
                                        storeId,
                                        generationId,
                                        key,
                                        tooLongReview,
                                        CONTENT,
                                        null,
                                        "COMPLAINT",
                                        false,
                                        Instant.now())))
                .isInstanceOf(DataIntegrityViolationException.class);

        // then
        assertThat(output.getAll())
                .contains("reply_review_check")
                .doesNotContain("포장이 아쉬웠어요", "죄송합니다");
    }

    /** 동시에 저장하고 응답을 모은다. 409로 거절된 요청은 비어 있다. */
    private List<Optional<ReplySaveResponse>> saveTogether(
            int count, IntFunction<ReplySaveRequest> requests) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Optional<ReplySaveResponse>> responses = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(count)) {
            List<Future<Optional<ReplySaveResponse>>> futures =
                    IntStream.range(0, count)
                            .mapToObj(i ->
                                    executor.submit(() -> {
                                        start.await();
                                        return trySave(requests.apply(i));
                                    }))
                            .toList();
            start.countDown();
            for (Future<Optional<ReplySaveResponse>> future : futures) {
                responses.add(future.get());
            }
        }
        return responses;
    }

    private Optional<ReplySaveResponse> trySave(ReplySaveRequest request) {
        try {
            return Optional.of(replyCommandService.save(memberId, key, request));
        } catch (BusinessException e) {
            assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.DUPLICATE_REQUEST);
            return Optional.empty();
        }
    }

    private void awaitBlockedInsert() {
        await().atMost(Duration.ofSeconds(10))
                .until(() ->
                        jdbc.sql(
                                        """
                                        SELECT EXISTS (
                                            SELECT 1 FROM pg_stat_activity
                                            WHERE datname = current_database()
                                              AND wait_event_type = 'Lock'
                                              AND query LIKE 'INSERT INTO reply %'
                                        )
                                        """)
                                .query(Boolean.class)
                                .single());
    }

    private ResultActions save(String body) throws Exception {
        return mockMvc.perform(
                post(URL)
                        .with(jwt().jwt(token -> token.subject(String.valueOf(memberId))))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private long idOf(String response) {
        return JsonPath.<Integer>read(response, "$.data.id").longValue();
    }

    private String body() {
        return """
        {"generationId":%d,"review":"%s","content":"%s","rating":3,"situation":"COMPLAINT",
         "causes":["PACKAGING","DELAY"],"urgent":true}
        """
                .formatted(generationId, REVIEW, CONTENT);
    }

    private String bodyWithoutReview() {
        return """
        {"generationId":%d,"review":null,"content":"%s","rating":null,"situation":null,
         "causes":[],"urgent":false}
        """
                .formatted(generationId, CONTENT);
    }

    private ReplySaveRequest request(String content, List<ReviewCause> causes) {
        return new ReplySaveRequest(
                generationId, REVIEW, content, (short) 3, ReviewSituation.COMPLAINT, causes, false);
    }

    private long createMember() {
        long id =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        jdbc.sql("INSERT INTO store (member_id) VALUES (?)").param(id).update();
        return id;
    }

    private long createGeneration(long memberId) {
        return jdbc.sql(
                        """
                        INSERT INTO generation (member_id, request_key, type, status, input_hash)
                        VALUES (?, ?, 'REVIEW', 'SUCCEEDED', 'hash') RETURNING id
                        """)
                .params(memberId, UUID.randomUUID())
                .query(Long.class)
                .single();
    }

    private void changeGenerationStatus(String status) {
        jdbc.sql("UPDATE generation SET status = ? WHERE id = ?")
                .params(status, generationId)
                .update();
    }

    private long storeId(long memberId) {
        return jdbc.sql("SELECT id FROM store WHERE member_id = ?")
                .param(memberId)
                .query(Long.class)
                .single();
    }

    private Map<String, Object> reply(long id) {
        return jdbc.sql("SELECT * FROM reply WHERE id = ?").param(id).query().singleRow();
    }

    private List<String> causes(long replyId) {
        return jdbc.sql("SELECT cause FROM reply_cause WHERE reply_id = ? ORDER BY cause")
                .param(replyId)
                .query(String.class)
                .list();
    }

    private long replyCount() {
        return jdbc.sql("SELECT count(*) FROM reply WHERE store_id = ?")
                .param(storeId(memberId))
                .query(Long.class)
                .single();
    }
}
