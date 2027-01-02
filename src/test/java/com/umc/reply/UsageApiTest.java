package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class UsageApiTest {

    private static final String URL = "/api/v1/usages/me";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private TransactionTemplate transactionTemplate;
    @MockitoBean private Clock clock;

    private long memberId;

    @BeforeEach
    void setUp() {
        memberId =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        setNow("2026-12-30T12:00:00+09:00");
    }

    @Test
    @DisplayName("로그인하지 않으면 사용량을 볼 수 없다")
    void unauthorized() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("이번 달에 처음 조회하면 30회로 시작하고, 다시 조회해도 한 줄만 있다")
    void firstOfMonth() throws Exception {
        for (int i = 0; i < 2; i++) {
            getUsage()
                    .andExpect(status().isOk())
                    .andExpect(
                            content()
                                    .json(
                                            """
                                            {"success":true,"code":"SUCCESS",
                                             "message":"요청에 성공했습니다.",
                                             "data":{"yearMonth":"2026-12","baseCount":30,
                                              "adCount":0,"usedCount":0,"remainingCount":30,
                                              "nextResetDate":"2027-01-01","dailyCounts":[]}}
                                            """,
                                            JsonCompareMode.STRICT));
        }
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    @DisplayName("날짜별 사용은 한국 날짜로 세고 돌려준 횟수는 뺀다")
    void dailyCounts() throws Exception {
        // given
        long usageId =
                jdbc.sql(
                                """
                                INSERT INTO monthly_usage (member_id, year_month, ad_count, used_count)
                                VALUES (?, '2026-12', 5, 4) RETURNING id
                                """)
                        .param(memberId)
                        .query(Long.class)
                        .single();
        use(usageId, "CONFIRMED", "2026-12-12T00:00:00+09:00");
        use(usageId, "CONFIRMED", "2026-12-02T23:59:59+09:00");
        use(usageId, "RESERVED", "2026-12-12T23:59:59+09:00");
        use(usageId, "CONFIRMED", "2026-12-13T00:00:00+09:00");
        use(usageId, "CANCELED", "2026-12-13T10:00:00+09:00");
        use(usageId, "CANCELED", "2026-12-20T10:00:00+09:00");

        // when & then
        getUsage()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.adCount").value(5))
                .andExpect(jsonPath("$.data.usedCount").value(4))
                .andExpect(jsonPath("$.data.remainingCount").value(31))
                .andExpect(
                        content()
                                .json(
                                        """
                                        {"data":{"dailyCounts":[
                                          {"date":"2026-12-02","count":1},
                                          {"date":"2026-12-12","count":2},
                                          {"date":"2026-12-13","count":1}]}}
                                        """));
    }

    @Test
    @DisplayName("한국 시간 1일 0시에 새 달로 바뀌고 지난달 사용은 섞이지 않는다")
    void monthBoundary() throws Exception {
        // given
        jdbc.sql(
                        """
                        INSERT INTO monthly_usage (member_id, year_month, used_count)
                        VALUES (?, '2026-12', 30)
                        """)
                .param(memberId)
                .update();

        // when & then
        setNow("2026-12-31T23:59:59+09:00");
        getUsage()
                .andExpect(jsonPath("$.data.yearMonth").value("2026-12"))
                .andExpect(jsonPath("$.data.remainingCount").value(0));

        setNow("2027-01-01T00:00:00+09:00");
        getUsage()
                .andExpect(jsonPath("$.data.yearMonth").value("2027-01"))
                .andExpect(jsonPath("$.data.remainingCount").value(30))
                .andExpect(jsonPath("$.data.nextResetDate").value("2027-02-01"));
    }

    @Test
    @DisplayName("이번 달 첫 조회가 동시에 와도 모두 성공하고 한 줄만 만든다")
    void concurrentFirstRequest() throws Exception {
        // given
        CountDownLatch start = new CountDownLatch(1);

        // when
        try (var executor = Executors.newFixedThreadPool(4)) {
            List<Future<Integer>> results =
                    IntStream.range(0, 4)
                            .mapToObj(i ->
                                    executor.submit(() -> {
                                        start.await();
                                        return getUsage().andReturn().getResponse().getStatus();
                                    }))
                            .toList();
            start.countDown();

            // then
            for (Future<Integer> result : results) {
                assertThat(result.get()).isEqualTo(200);
            }
        }
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    @DisplayName("조회하는 동안 차감돼도 사용 횟수와 날짜별 합계가 같다")
    void readWhileCharging() throws Exception {
        // given
        getUsage();
        long usageId =
                jdbc.sql("SELECT id FROM monthly_usage WHERE member_id = ?")
                        .param(memberId)
                        .query(Long.class)
                        .single();

        CountDownLatch firstRead = new CountDownLatch(1);

        try (var executor = Executors.newSingleThreadExecutor()) {
            // when: 차감이 먼저 끝나 버리지 않도록 첫 조회를 기다렸다가 나머지를 차감한다
            Future<Boolean> charging =
                    executor.submit(() -> {
                        charge(usageId);
                        boolean read = firstRead.await(10, TimeUnit.SECONDS);
                        for (int i = 1; i < 30; i++) {
                            charge(usageId);
                        }
                        return read;
                    });

            // then
            while (!charging.isDone()) {
                expectSameCount();
                firstRead.countDown();
            }
            assertThat(charging.get()).isTrue();
        }
        expectSameCount();
        getUsage().andExpect(jsonPath("$.data.usedCount").value(30));
    }

    @Test
    @DisplayName("탈퇴한 회원의 토큰이면 401 응답을 받는다")
    void withdrawnMember() throws Exception {
        // given
        jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();

        // when & then
        getUsage()
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    private void setNow(String now) {
        given(clock.instant()).willReturn(Instant.from(OffsetDateTime.parse(now)));
    }

    private ResultActions getUsage() throws Exception {
        return mockMvc.perform(
                get(URL).with(jwt().jwt(token -> token.subject(String.valueOf(memberId)))));
    }

    private void use(long usageId, String status, String createdAt) {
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
                        INSERT INTO usage_history (monthly_usage_id, generation_id, status, created_at)
                        VALUES (?, ?, ?, ?)
                        """)
                .params(usageId, generationId, status, OffsetDateTime.parse(createdAt))
                .update();
    }

    private void charge(long usageId) {
        transactionTemplate.executeWithoutResult(status -> {
            use(usageId, "RESERVED", "2026-12-30T12:00:00+09:00");
            jdbc.sql("UPDATE monthly_usage SET used_count = used_count + 1 WHERE id = ?")
                    .param(usageId)
                    .update();
        });
    }

    private void expectSameCount() throws Exception {
        String body = getUsage().andReturn().getResponse().getContentAsString();
        List<Integer> counts = JsonPath.read(body, "$.data.dailyCounts[*].count");
        assertThat(counts.stream().mapToInt(Integer::intValue).sum())
                .isEqualTo(JsonPath.<Integer>read(body, "$.data.usedCount"));
    }

    private long countRows() {
        return jdbc.sql("SELECT count(*) FROM monthly_usage WHERE member_id = ?")
                .param(memberId)
                .query(Long.class)
                .single();
    }
}
