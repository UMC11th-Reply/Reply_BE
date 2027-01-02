package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.domain.auth.exception.AuthErrorCode;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.external.social.SocialTokenVerifier;
import com.umc.reply.global.security.Sha256;
import java.util.ArrayList;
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

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AuthApiTest {

    private static final String LOGIN = "/api/v1/auth/social-login";
    private static final String REISSUE = "/api/v1/auth/token/reissue";
    private static final String LOGOUT = "/api/v1/auth/logout";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @MockitoBean private SocialTokenVerifier socialTokenVerifier;

    private String socialId;

    @BeforeEach
    void setUp() {
        jdbc.sql("DELETE FROM member_terms_agreement").update();
        jdbc.sql("DELETE FROM terms").update();
        socialId = UUID.randomUUID().toString();
        given(socialTokenVerifier.verify(any(), eq("valid"), any())).willReturn(socialId);
    }

    @Test
    @DisplayName("처음 로그인하면 회원과 빈 가게를 만들고, 다시 로그인하면 같은 회원이다")
    void signUpAndLogin() throws Exception {
        login().andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isNewMember").value(true))
                .andExpect(jsonPath("$.data.requiredTermsAgreed").value(false))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
        login().andExpect(jsonPath("$.data.isNewMember").value(false));

        assertThat(memberIds()).hasSize(1);
        assertThat(count("SELECT count(*) FROM store WHERE member_id = ?", memberIds().get(0)))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("소셜 회원 번호가 같아도 Apple과 카카오는 다른 회원이다")
    void providersAreSeparate() throws Exception {
        login();
        send(LOGIN, body("APPLE", "\"code\""), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isNewMember").value(true));

        assertThat(memberIds()).hasSize(2).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("같은 소셜 계정이 동시에 처음 로그인해도 회원은 한 명만 생긴다")
    void signUpConcurrently() throws Exception {
        List<Integer> statuses =
                concurrently(5, () -> login().andReturn().getResponse().getStatus());

        assertThat(statuses).containsOnly(200);
        assertThat(memberIds()).hasSize(1);
    }

    @Test
    @DisplayName("재발급 토큰은 원문이 아니라 해시로 저장하고 30일 동안 쓴다")
    void storeHashOnly() throws Exception {
        String refreshToken = refreshToken(login());

        assertThat(
                        count(
                                """
                                SELECT count(*) FROM refresh_token WHERE token_hash = ?
                                AND expires_at BETWEEN now() + interval '29 days 23 hours'
                                AND now() + interval '30 days'
                                """,
                                Sha256.hex(refreshToken)))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("시행 중인 최신 필수 약관에 모두 동의했을 때만 requiredTermsAgreed가 true다")
    void requiredTerms() throws Exception {
        // given
        login();
        long memberId = memberIds().get(0);
        long oldService = terms("SERVICE", "1", true, "-2 days");
        long service = terms("SERVICE", "2", true, "-1 day");
        long privacy = terms("PRIVACY", "1", true, "-1 day");
        terms("PRIVACY", "2", true, "1 day");
        terms("MARKETING", "1", false, "-1 day");

        // when & then
        agree(memberId, oldService, true);
        agree(memberId, privacy, true);
        login().andExpect(jsonPath("$.data.requiredTermsAgreed").value(false));
        agree(memberId, service, true);
        login().andExpect(jsonPath("$.data.requiredTermsAgreed").value(true));
        jdbc.sql("UPDATE member_terms_agreement SET agreed = false WHERE terms_id = ?")
                .param(privacy)
                .update();
        login().andExpect(jsonPath("$.data.requiredTermsAgreed").value(false));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"provider\":\"GOOGLE\",\"idToken\":\"valid\",\"nonce\":\"n\"}",
                "{\"provider\":1,\"idToken\":\"valid\",\"nonce\":\"n\"}",
                "{\"provider\":\"1\",\"idToken\":\"valid\",\"nonce\":\"n\"}",
                "{\"provider\":\"KAKAO\",\"idToken\":\" \",\"nonce\":\"n\"}",
                "{\"provider\":\"KAKAO\",\"idToken\":\"valid\"}",
                "{\"provider\":\"APPLE\",\"idToken\":\"valid\",\"nonce\":\"n\"}"
            })
    @DisplayName("필수값이 없거나 틀리면 400 응답을 받고 가입되지 않는다")
    void invalidLogin(String body) throws Exception {
        send(LOGIN, body, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));

        assertThat(memberIds()).isEmpty();
    }

    @Test
    @DisplayName("소셜 확인에 실패하면 그 이유의 코드로 응답하고 가입되지 않는다")
    void socialFailure() throws Exception {
        given(socialTokenVerifier.verify(eq(SocialProvider.KAKAO), any(), any()))
                .willThrow(new BusinessException(AuthErrorCode.SOCIAL_TOKEN_INVALID))
                .willThrow(new BusinessException(AuthErrorCode.SOCIAL_UNAVAILABLE));

        login().andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_SOCIAL_TOKEN_INVALID"));
        login().andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_SOCIAL_UNAVAILABLE"));
        assertThat(memberIds()).isEmpty();
    }

    @Test
    @DisplayName("재발급하면 새 토큰을 받고 이전 토큰은 쓸 수 없다. 만료된 accessToken이 붙어 있어도 된다")
    void reissue() throws Exception {
        String first = refreshToken(login());

        String second =
                refreshToken(send(REISSUE, refresh(first), "expired").andExpect(status().isOk()));

        assertThat(second).isNotEqualTo(first);
        expectInvalidRefresh(send(REISSUE, refresh(first), null));
        send(REISSUE, refresh(second), null).andExpect(status().isOk());
    }

    @Test
    @DisplayName("같은 재발급 토큰이 동시에 오면 한 요청만 성공한다")
    void reissueConcurrently() throws Exception {
        String token = refreshToken(login());

        List<Integer> statuses =
                concurrently(
                        5,
                        () ->
                                send(REISSUE, refresh(token), null)
                                        .andReturn()
                                        .getResponse()
                                        .getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(200, 401, 401, 401, 401);
    }

    @Test
    @DisplayName("만료됐거나 모르는 재발급 토큰은 AUTH_REFRESH_TOKEN_INVALID 응답을 받는다")
    void invalidRefresh() throws Exception {
        String token = refreshToken(login());
        jdbc.sql("UPDATE refresh_token SET expires_at = now() WHERE token_hash = ?")
                .param(Sha256.hex(token))
                .update();

        expectInvalidRefresh(send(REISSUE, refresh(token), null));
        expectInvalidRefresh(send(REISSUE, refresh("r_unknown"), null));
        send(REISSUE, "{}", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @Test
    @DisplayName("로그아웃하면 이 기기의 토큰만 지우고, 다시 보내도 200이다")
    void logout() throws Exception {
        ResultActions login = login();
        String token = refreshToken(login);
        String otherDevice = refreshToken(login());

        for (int i = 0; i < 2; i++) {
            send(LOGOUT, refresh(token), accessToken(login))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").isEmpty());
        }

        expectInvalidRefresh(send(REISSUE, refresh(token), null));
        send(REISSUE, refresh(otherDevice), null).andExpect(status().isOk());
    }

    @Test
    @DisplayName("로그아웃하면 이 기기의 푸시 토큰만 지우고, 다른 회원의 푸시 토큰은 지우지 않는다")
    void logoutDeviceToken() throws Exception {
        ResultActions login = login();
        long memberId = memberIds().getFirst();
        String mine = saveDeviceToken(memberId);
        String otherDevice = saveDeviceToken(memberId);
        given(socialTokenVerifier.verify(any(), eq("valid"), any()))
                .willReturn(UUID.randomUUID().toString());
        ResultActions other = login();

        send(LOGOUT, logoutBody(refreshToken(other), mine), accessToken(other))
                .andExpect(status().isOk());
        assertThat(deviceTokens(memberId)).containsExactlyInAnyOrder(mine, otherDevice);

        send(LOGOUT, logoutBody(refreshToken(login), "\\u0000"), accessToken(login))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        send(LOGOUT, logoutBody(refreshToken(login), mine), accessToken(login))
                .andExpect(status().isOk());
        assertThat(deviceTokens(memberId)).containsExactly(otherDevice);
    }

    @Test
    @DisplayName("다른 회원의 재발급 토큰은 지울 수 없고, 로그인하지 않으면 로그아웃할 수 없다")
    void logoutOther() throws Exception {
        String victim = refreshToken(login());
        given(socialTokenVerifier.verify(any(), eq("valid"), any()))
                .willReturn(UUID.randomUUID().toString());

        send(LOGOUT, refresh(victim), accessToken(login())).andExpect(status().isOk());
        send(LOGOUT, refresh(victim), null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));

        send(REISSUE, refresh(victim), null).andExpect(status().isOk());
    }

    private String saveDeviceToken(long memberId) {
        String token = UUID.randomUUID().toString();
        jdbc.sql("INSERT INTO device_token (member_id, token) VALUES (?, ?)")
                .params(memberId, token)
                .update();
        return token;
    }

    private List<String> deviceTokens(long memberId) {
        return jdbc.sql("SELECT token FROM device_token WHERE member_id = ?")
                .param(memberId)
                .query(String.class)
                .list();
    }

    private String logoutBody(String refreshToken, String deviceToken) {
        return "{\"refreshToken\":\"%s\",\"deviceToken\":\"%s\"}"
                .formatted(refreshToken, deviceToken);
    }

    private ResultActions login() throws Exception {
        return send(LOGIN, body("KAKAO", "null"), null);
    }

    private ResultActions send(String url, String body, String accessToken) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (accessToken != null) {
            request.header("Authorization", "Bearer " + accessToken);
        }
        return mockMvc.perform(request);
    }

    private String body(String provider, String code) {
        return "{\"provider\":\"%s\",\"idToken\":\"valid\",\"authorizationCode\":%s,\"nonce\":\"n\"}"
                .formatted(provider, code);
    }

    private String refresh(String token) {
        return "{\"refreshToken\":\"" + token + "\"}";
    }

    private void expectInvalidRefresh(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REFRESH_TOKEN_INVALID"));
    }

    private String refreshToken(ResultActions result) throws Exception {
        return read(result, "$.data.refreshToken");
    }

    private String accessToken(ResultActions result) throws Exception {
        return read(result, "$.data.accessToken");
    }

    private String read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    private List<Long> memberIds() {
        return jdbc.sql("SELECT member_id FROM social_account WHERE provider_user_id = ?")
                .param(socialId)
                .query(Long.class)
                .list();
    }

    private long count(String sql, Object param) {
        return jdbc.sql(sql).param(param).query(Long.class).single();
    }

    private long terms(String type, String version, boolean required, String effectiveFromNow) {
        return jdbc.sql(
                        """
                        INSERT INTO terms (type, version, required, content_url, effective_at)
                        VALUES (?, ?, ?, 'https://example.com', now() + ?::interval) RETURNING id
                        """)
                .params(type, version, required, effectiveFromNow)
                .query(Long.class)
                .single();
    }

    private void agree(long memberId, long termsId, boolean agreed) {
        jdbc.sql(
                        "INSERT INTO member_terms_agreement (member_id, terms_id, agreed) VALUES (?, ?, ?)")
                .params(memberId, termsId, agreed)
                .update();
    }

    private <T> List<T> concurrently(int count, Callable<T> task) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(count)) {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                futures.add(
                        executor.submit(() -> {
                            start.await();
                            return task.call();
                        }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
