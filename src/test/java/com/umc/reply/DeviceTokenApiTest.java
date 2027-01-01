package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.notification.dto.request.DeviceTokenRegisterRequest;
import com.umc.reply.domain.notification.service.command.DeviceTokenCommandService;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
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
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class DeviceTokenApiTest {

    private static final String URL = "/api/v1/members/me/device-tokens";

    @Autowired private DeviceTokenCommandService deviceTokenCommandService;
    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private TransactionTemplate transactionTemplate;
    @MockitoBean private Clock clock;

    private long memberId;
    private String token;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        setNow("2026-12-28T14:07:00+09:00");
        memberId = createMember();
        token = newToken();
    }

    @Test
    @DisplayName("로그인하지 않으면 기기 토큰을 등록할 수 없다")
    void unauthorized() throws Exception {
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("기기 토큰을 등록하고, 같은 토큰을 다시 보내면 등록 시각만 바뀐다")
    void register() throws Exception {
        // when
        ResultActions first = register(memberId, token);
        long id = idOf(token);
        setNow("2026-12-29T09:00:00+09:00");
        ResultActions second = register(memberId, token);

        // then
        expectRegistered(first, id, "2026-12-28T14:07:00+09:00");
        expectRegistered(second, id, "2026-12-29T09:00:00+09:00");
        assertThat(tokensOf(memberId)).containsExactly(token);
    }

    @Test
    @DisplayName("한 회원이 기기를 여러 대 등록할 수 있다")
    void severalDevices() throws Exception {
        String other = newToken();

        register(memberId, token).andExpect(status().isOk());
        register(memberId, other).andExpect(status().isOk());

        assertThat(tokensOf(memberId)).containsExactly(token, other);
    }

    @Test
    @DisplayName("같은 기기에 다른 회원이 로그인하면 토큰이 그 회원의 것으로 바뀐다")
    void changeMember() throws Exception {
        // given
        register(memberId, token);
        long id = idOf(token);
        long nextMemberId = createMember();

        // when
        ResultActions result = register(nextMemberId, token);

        // then
        expectRegistered(result, id, "2026-12-28T14:07:00+09:00");
        assertThat(tokensOf(memberId)).isEmpty();
        assertThat(tokensOf(nextMemberId)).containsExactly(token);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "{} | 기기 토큰을 보내 주세요.",
                "{\"token\":null} | 기기 토큰을 보내 주세요.",
                "{\"token\":\"\"} | 기기 토큰의 형식을 확인해 주세요.",
                "{\"token\":\" \"} | 기기 토큰의 형식을 확인해 주세요.",
                "{\"token\":\"device token\"} | 기기 토큰의 형식을 확인해 주세요.",
                "{\"token\":\"token\\n\"} | 기기 토큰의 형식을 확인해 주세요.",
                "{\"token\":\"token\\u0000\"} | 기기 토큰의 형식을 확인해 주세요.",
                "{\"token\":\"토큰\"} | 기기 토큰의 형식을 확인해 주세요."
            })
    @DisplayName("기기 토큰이 없거나 형식이 틀리면 저장하지 않고 이유를 알려 준다")
    void invalid(String body, String message) throws Exception {
        expectInvalid(send(memberId, body), message);
    }

    @Test
    @DisplayName("기기 토큰은 2,000자까지 등록할 수 있다")
    void longToken() throws Exception {
        String longest = Stream.generate(this::newToken).limit(50).reduce("", String::concat);
        longest = longest.substring(0, 2000);

        register(memberId, longest).andExpect(status().isOk());
        expectInvalid(register(createMember(), longest + "a"), "기기 토큰의 형식을 확인해 주세요.");

        assertThat(tokensOf(memberId)).containsExactly(longest);
    }

    @Test
    @DisplayName("탈퇴한 회원의 토큰이면 401 응답을 받는다")
    void unknownMember() throws Exception {
        register(Long.MAX_VALUE, token)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("같은 토큰을 두 회원이 동시에 등록해도 한 줄만 남는다")
    void registerConcurrently() throws Exception {
        long otherMemberId = createMember();
        try (var executor = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 10; round++) {
                // given
                String shared = newToken();
                CountDownLatch start = new CountDownLatch(1);

                // when
                List<Future<Integer>> results =
                        Stream.of(memberId, otherMemberId)
                                .map(id ->
                                        executor.submit(() -> {
                                            start.await();
                                            return register(id, shared)
                                                    .andReturn()
                                                    .getResponse()
                                                    .getStatus();
                                        }))
                                .toList();
                start.countDown();

                // then
                assertThat(List.of(results.get(0).get(), results.get(1).get()))
                        .containsExactly(200, 200);
                assertThat(count(shared)).isEqualTo(1);
            }
        }
    }

    @Test
    @DisplayName("로그아웃한 기기의 토큰만 지우고, 토큰이 없으면 아무것도 지우지 않는다")
    void delete() throws Exception {
        // given
        String other = newToken();
        register(memberId, token);
        register(memberId, other);

        // when & then
        deviceTokenCommandService.delete(memberId, null);
        deviceTokenCommandService.delete(memberId, newToken());
        assertThat(tokensOf(memberId)).containsExactly(token, other);

        deviceTokenCommandService.delete(memberId, token);
        deviceTokenCommandService.delete(memberId, token);
        assertThat(tokensOf(memberId)).containsExactly(other);
    }

    @Test
    @DisplayName("다른 회원의 것이 된 토큰은 이전 회원이 로그아웃해도 지우지 않는다")
    void deleteOthers() throws Exception {
        // given
        long nextMemberId = createMember();
        register(memberId, token);
        register(nextMemberId, token);

        // when
        deviceTokenCommandService.delete(memberId, token);

        // then
        assertThat(tokensOf(nextMemberId)).containsExactly(token);
    }

    @Test
    @DisplayName("로그아웃이 취소되면 기기 토큰도 지우지 않는다")
    void deleteRollback() throws Exception {
        register(memberId, token);

        transactionTemplate.executeWithoutResult(status -> {
            deviceTokenCommandService.delete(memberId, token);
            status.setRollbackOnly();
        });

        assertThat(tokensOf(memberId)).containsExactly(token);
    }

    @Test
    @DisplayName("요청을 글자로 바꿔도 기기 토큰이 보이지 않는다")
    void hideToken() {
        assertThat(new DeviceTokenRegisterRequest(token).toString()).doesNotContain(token);
    }

    private ResultActions register(long memberId, String token) throws Exception {
        return send(memberId, body(token));
    }

    private ResultActions send(long memberId, String body) throws Exception {
        return mockMvc.perform(
                put(URL).with(jwt().jwt(jwt -> jwt.subject(String.valueOf(memberId))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private void expectRegistered(ResultActions result, long id, String updatedAt)
            throws Exception {
        result.andExpect(status().isOk())
                .andExpect(
                        content()
                                .json(
                                        """
                                        {"success":true,"code":"SUCCESS","message":"요청에 성공했습니다.",
                                         "data":{"id":%d,"updatedAt":"%s"}}
                                        """
                                                .formatted(id, updatedAt),
                                        JsonCompareMode.STRICT));
    }

    private void expectInvalid(ResultActions result, String message) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"))
                .andExpect(jsonPath("$.data.token").value(message));
    }

    private void setNow(String now) {
        given(clock.instant()).willReturn(OffsetDateTime.parse(now).toInstant());
    }

    private long createMember() {
        return jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                .query(Long.class)
                .single();
    }

    private long idOf(String token) {
        return jdbc.sql("SELECT id FROM device_token WHERE token = ?")
                .param(token)
                .query(Long.class)
                .single();
    }

    private long count(String token) {
        return jdbc.sql("SELECT count(*) FROM device_token WHERE token = ?")
                .param(token)
                .query(Long.class)
                .single();
    }

    private List<String> tokensOf(long memberId) {
        return jdbc.sql("SELECT token FROM device_token WHERE member_id = ? ORDER BY id")
                .param(memberId)
                .query(String.class)
                .list();
    }

    private String newToken() {
        return "token:" + UUID.randomUUID();
    }

    private static String body(String token) {
        return "{\"token\":\"%s\"}".formatted(token);
    }
}
