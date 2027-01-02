package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.domain.auth.exception.AuthErrorCode;
import com.umc.reply.domain.auth.service.command.SignUpCommandService;
import com.umc.reply.domain.auth.service.command.TokenCommandService;
import com.umc.reply.domain.member.service.command.WithdrawnMemberCommandService;
import com.umc.reply.domain.usage.entity.MonthlyUsage;
import com.umc.reply.global.external.social.KakaoUnlinkClient;
import com.umc.reply.global.external.storage.StorageClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class WithdrawApiTest {

    private static final String ME = "/api/v1/members/me";
    private static final String USER = "withdraw-1";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private SignUpCommandService signUpCommandService;
    @Autowired private WithdrawnMemberCommandService withdrawnMemberCommandService;
    @Autowired private TokenCommandService tokenCommandService;
    @Autowired private TransactionTemplate transactionTemplate;
    @MockitoBean private StorageClient storageClient;
    @MockitoBean private KakaoUnlinkClient kakaoUnlinkClient;
    @MockitoBean private Clock clock;

    @BeforeEach
    void setUp() {
        now("2026-12-31T14:59:59Z");
        clear();
    }

    @AfterEach
    void clear() {
        jdbc.sql(
                        """
                        DELETE FROM member WHERE id IN (
                          SELECT member_id FROM social_account
                          WHERE provider_user_id LIKE 'withdraw-%')
                        """)
                .update();
        jdbc.sql("DELETE FROM withdrawn_member").update();
    }

    @Test
    @DisplayName("본인 데이터와 사진만 지우고 카카오 연결을 끊는다. 두 번째 요청은 401이다")
    void withdraw() throws Exception {
        long memberId = signUp(SocialProvider.KAKAO, USER);
        long other = signUp(SocialProvider.KAKAO, "withdraw-2");

        withdraw(memberId).andExpect(status().isOk());

        assertThat(count("member WHERE id = " + memberId)).isZero();
        for (String table : List.of("social_account", "store", "refresh_token", "monthly_usage")) {
            assertThat(count(table + " WHERE member_id = " + memberId)).isZero();
        }
        assertThat(count("store WHERE member_id = " + other)).isOne();
        verify(storageClient).deleteAll("profile/" + memberId + "/");
        verify(storageClient).deleteAll("feedback/" + memberId + "/");
        verify(kakaoUnlinkClient).unlink(USER);

        withdraw(memberId)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        mockMvc.perform(get(ME).with(login(memberId))).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(ME)).andExpect(status().isUnauthorized());
        for (String path :
                List.of(
                        ME + "/profile-image/upload-url",
                        "/api/v1/feedbacks/images/presigned-url")) {
            mockMvc.perform(
                            post(path)
                                    .with(login(memberId))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"contentType\":\"image/png\",\"sizeBytes\":1000}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        }
        verify(storageClient, never()).presignUpload(any(), any(), anyLong(), any());
    }

    @Test
    @DisplayName("탈퇴와 토큰 재발급이 겹쳐도 서로 기다리다 실패하지 않는다")
    void withdrawWhileReissuing() throws Exception {
        String refreshToken =
                signUpCommandService.loginOrSignUp(SocialProvider.KAKAO, USER).refreshToken();
        long memberId = memberIdOf(SocialProvider.KAKAO, USER);

        try (var executor = Executors.newSingleThreadExecutor()) {
            Future<?> reissue =
                    transactionTemplate.execute(status -> {
                        jdbc.sql("SELECT id FROM member WHERE id = ? FOR UPDATE")
                                .param(memberId)
                                .query(Long.class)
                                .single();
                        Future<?> started =
                                executor.submit(() -> tokenCommandService.reissue(refreshToken));
                        await().atMost(Duration.ofSeconds(5))
                                .until(() ->
                                        count(
                                                        "pg_stat_activity WHERE datname = current_database()"
                                                                + " AND wait_event_type = 'Lock'")
                                                == 1);
                        jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();
                        return started;
                    });

            assertThatThrownBy(reissue::get)
                    .cause()
                    .hasFieldOrPropertyWithValue("errorCode", AuthErrorCode.REFRESH_TOKEN_INVALID);
        }
        assertThat(count("member WHERE id = " + memberId)).isZero();
    }

    @Test
    @DisplayName("탈퇴하는 사이에 달이 바뀌면 지난달 횟수를 남기지 않는다")
    void monthChangesWhileWithdrawing() {
        MonthlyUsage december = mock(MonthlyUsage.class);
        given(december.getYearMonth()).willReturn("2026-12");
        now("2026-12-31T15:00:00Z");

        withdrawnMemberCommandService.record(SocialProvider.KAKAO, USER, december);

        assertThat(count("withdrawn_member")).isZero();
    }

    @Test
    @DisplayName("사진 삭제와 카카오 연결 해제가 실패해도 탈퇴는 끝난다")
    void externalFailure() throws Exception {
        long memberId = signUp(SocialProvider.KAKAO, USER);
        willThrow(new IllegalStateException()).given(storageClient).deleteAll(any());
        willThrow(new IllegalStateException()).given(kakaoUnlinkClient).unlink(any());

        withdraw(memberId).andExpect(status().isOk());

        assertThat(count("member WHERE id = " + memberId)).isZero();
        verify(storageClient).deleteAll("feedback/" + memberId + "/");
    }

    @Test
    @DisplayName("Apple 회원은 카카오 연결 해제를 부르지 않는다")
    void apple() throws Exception {
        withdraw(signUp(SocialProvider.APPLE, USER)).andExpect(status().isOk());

        verify(kakaoUnlinkClient, never()).unlink(any());
    }

    @Test
    @DisplayName("같은 달에 다시 가입하면 횟수를 이어받고 기록을 지운다. 기록에는 회원 번호 원문이 없다")
    void carryOver() throws Exception {
        long memberId = signUp(SocialProvider.KAKAO, USER);
        use(memberId, 7, 5);
        withdraw(memberId).andExpect(status().isOk());

        String hash =
                jdbc.sql("SELECT identity_hash FROM withdrawn_member").query(String.class).single();
        assertThat(hash).hasSize(64).doesNotContain(USER);

        long apple = signUp(SocialProvider.APPLE, USER);
        assertThat(count("monthly_usage WHERE member_id = " + apple)).isZero();

        long again = signUp(SocialProvider.KAKAO, USER);
        assertThat(again).isNotEqualTo(memberId);
        assertThat(
                        count(
                                "monthly_usage WHERE used_count = 7 AND ad_count = 5 AND member_id = "
                                        + again))
                .isOne();
        assertThat(count("withdrawn_member")).isZero();
    }

    @Test
    @DisplayName("한국 시간으로 달이 바뀐 뒤 가입하면 이어받지 않는다")
    void nextMonth() throws Exception {
        long memberId = signUp(SocialProvider.KAKAO, USER);
        use(memberId, 7, 5);
        withdraw(memberId).andExpect(status().isOk());

        now("2026-12-31T15:00:00Z");
        long again = signUp(SocialProvider.KAKAO, USER);

        assertThat(count("monthly_usage WHERE member_id = " + again)).isZero();
        assertThat(count("withdrawn_member")).isZero();
    }

    @Test
    @DisplayName("정리는 지난달 기록만 지운다")
    void deleteExpired() throws Exception {
        withdraw(signUp(SocialProvider.KAKAO, USER));
        withdrawnMemberCommandService.deleteExpired();
        assertThat(count("withdrawn_member")).isOne();

        now("2026-12-31T15:00:00Z");
        withdraw(signUp(SocialProvider.KAKAO, "withdraw-2"));
        withdrawnMemberCommandService.deleteExpired();
        assertThat(count("withdrawn_member")).isOne();
    }

    @Test
    @DisplayName("탈퇴를 동시에 여러 번 눌러도 한 번만 처리한다")
    void concurrently() throws Exception {
        long memberId = signUp(SocialProvider.KAKAO, USER);
        use(memberId, 7, 5);
        Callable<Integer> request = () -> withdraw(memberId).andReturn().getResponse().getStatus();
        List<Integer> statuses = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(4)) {
            for (Future<Integer> future :
                    executor.invokeAll(List.of(request, request, request, request))) {
                statuses.add(future.get());
            }
        }

        assertThat(statuses).containsExactlyInAnyOrder(200, 401, 401, 401);
        assertThat(count("withdrawn_member WHERE used_count = 7")).isOne();
    }

    private void now(String instant) {
        given(clock.instant()).willReturn(Instant.parse(instant));
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
    }

    private long signUp(SocialProvider provider, String providerUserId) {
        signUpCommandService.loginOrSignUp(provider, providerUserId);
        return memberIdOf(provider, providerUserId);
    }

    private long memberIdOf(SocialProvider provider, String providerUserId) {
        return jdbc.sql(
                        "SELECT member_id FROM social_account WHERE provider = ? AND provider_user_id = ?")
                .params(provider.name(), providerUserId)
                .query(Long.class)
                .single();
    }

    private void use(long memberId, int used, int ad) {
        jdbc.sql(
                        """
                        INSERT INTO monthly_usage (member_id, year_month, used_count, ad_count)
                        VALUES (?, '2026-12', ?, ?)
                        """)
                .params(memberId, used, ad)
                .update();
    }

    private long count(String from) {
        return jdbc.sql("SELECT count(*) FROM " + from).query(Long.class).single();
    }

    private ResultActions withdraw(long memberId) throws Exception {
        return mockMvc.perform(delete(ME).with(login(memberId)));
    }

    private static RequestPostProcessor login(long memberId) {
        return jwt().jwt(token -> token.subject(String.valueOf(memberId)));
    }
}
