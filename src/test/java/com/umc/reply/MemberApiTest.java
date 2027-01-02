package com.umc.reply;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MemberApiTest {

    private static final String ME = "/api/v1/members/me";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;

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

        jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();
        mockMvc.perform(get(ME).with(login(memberId)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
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
