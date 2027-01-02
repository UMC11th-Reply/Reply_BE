package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.notification.port.PushSetting;
import com.umc.reply.domain.notification.port.PushSettingReader;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MemberApiTest {

    private static final String ME = "/api/v1/members/me";
    private static final String SETTINGS = ME + "/settings";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private PushSettingReader pushSettingReader;

    private long memberId;

    @BeforeEach
    void setUp() {
        jdbc.sql("DELETE FROM terms").update();
        memberId = member("KAKAO", "member-api-1");
    }

    @AfterEach
    void clear() {
        jdbc.sql(
                        """
                        DELETE FROM member WHERE id IN (
                          SELECT member_id FROM social_account
                          WHERE provider_user_id LIKE 'member-api-%')
                        """)
                .update();
        jdbc.sql("DELETE FROM terms").update();
    }

    @Test
    @DisplayName("로그인한 회원의 정보만 준다")
    void myInfo() throws Exception {
        long other = member("APPLE", "member-api-2");
        long terms =
                jdbc.sql(
                                """
                                INSERT INTO terms (type, version, required, content_url, effective_at)
                                VALUES ('SERVICE', '1', true, 'https://example.com', now())
                                RETURNING id
                                """)
                        .query(Long.class)
                        .single();
        jdbc.sql(
                        "INSERT INTO member_terms_agreement (member_id, terms_id, agreed) VALUES (?, ?, true)")
                .params(memberId, terms)
                .update();

        mockMvc.perform(get(ME).with(login(memberId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(memberId))
                .andExpect(jsonPath("$.data.provider").value("KAKAO"))
                .andExpect(jsonPath("$.data.requiredTermsAgreed").value(true))
                .andExpect(jsonPath("$.data.createdAt").value(endsWith("+09:00")));
        mockMvc.perform(get(ME).with(login(other)))
                .andExpect(jsonPath("$.data.id").value(other))
                .andExpect(jsonPath("$.data.provider").value("APPLE"))
                .andExpect(jsonPath("$.data.requiredTermsAgreed").value(false));
    }

    @Test
    @DisplayName("로그인하지 않았거나 탈퇴한 회원이면 401이다")
    void unauthorized() throws Exception {
        mockMvc.perform(get(ME)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(SETTINGS)).andExpect(status().isUnauthorized());

        jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();
        mockMvc.perform(get(ME).with(login(memberId)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        mockMvc.perform(get(SETTINGS).with(login(memberId))).andExpect(status().isUnauthorized());
        change("{\"allAlert\":false}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("보낸 알림 설정만 바뀌고, 전체 알림을 껐다 켜도 나머지는 그대로다")
    void settings() throws Exception {
        long other = member("APPLE", "member-api-2");
        expectSettings(
                mockMvc.perform(get(SETTINGS).with(login(memberId))), true, true, false, true);

        expectSettings(change("{\"serviceAlert\":true}"), true, true, true, true);
        expectSettings(
                change("{\"allAlert\":false,\"creditAlert\":false}"), false, false, true, true);
        expectSettings(change("{\"allAlert\":true}"), true, false, true, true);
        expectSettings(change("{}"), true, false, true, true);
        expectSettings(
                mockMvc.perform(get(SETTINGS).with(login(memberId))), true, false, true, true);
        expectSettings(mockMvc.perform(get(SETTINGS).with(login(other))), true, true, false, true);

        // 푸시를 보낼 때도 저장한 설정을 따른다.
        assertThat(pushSettingReader.read(memberId))
                .isEqualTo(new PushSetting(true, false, true, true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "1", "\"true\"", "\"\"", "{}", "[]"})
    @DisplayName("알림 설정이 true나 false가 아니면 400이고 아무것도 바뀌지 않는다")
    void invalidSettings(String value) throws Exception {
        change("{\"allAlert\":false,\"reportAlert\":" + value + "}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        expectSettings(
                mockMvc.perform(get(SETTINGS).with(login(memberId))), true, true, false, true);
    }

    private ResultActions change(String body) throws Exception {
        return mockMvc.perform(
                patch(SETTINGS)
                        .with(login(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private static void expectSettings(
            ResultActions result, boolean all, boolean credit, boolean service, boolean report)
            throws Exception {
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allAlert").value(all))
                .andExpect(jsonPath("$.data.creditAlert").value(credit))
                .andExpect(jsonPath("$.data.serviceAlert").value(service))
                .andExpect(jsonPath("$.data.reportAlert").value(report));
    }

    private long member(String provider, String providerUserId) {
        long id =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        jdbc.sql(
                        "INSERT INTO social_account (member_id, provider, provider_user_id) VALUES (?, ?, ?)")
                .params(id, provider, providerUserId)
                .update();
        return id;
    }

    private static RequestPostProcessor login(long memberId) {
        return jwt().jwt(token -> token.subject(String.valueOf(memberId)));
    }
}
