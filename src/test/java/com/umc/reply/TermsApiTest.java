package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.member.service.query.TermsQueryService;
import java.util.List;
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
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class TermsApiTest {

    private static final String ACTIVE = "/api/v1/terms/active";
    private static final String AGREE = "/api/v1/members/me/terms-agreements";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private TermsQueryService termsQueryService;

    private long memberId;
    private long oldService;
    private long service;
    private long privacy;
    private long nextPrivacy;
    private long marketing;

    @BeforeEach
    void setUp() {
        clear();
        memberId =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        marketing = terms("MARKETING", "1.0", false, "-1 day");
        oldService = terms("SERVICE", "1.0", true, "-2 days");
        service = terms("SERVICE", "2.0", true, "-1 day");
        privacy = terms("PRIVACY", "1.0", true, "-1 day");
        nextPrivacy = terms("PRIVACY", "2.0", true, "1 day");
    }

    @AfterEach
    void clear() {
        jdbc.sql("DELETE FROM member_terms_agreement").update();
        jdbc.sql("DELETE FROM terms").update();
    }

    @Test
    @DisplayName("종류마다 지금 시행 중인 최신 약관을 한 개씩 준다")
    void active() throws Exception {
        mockMvc.perform(get(ACTIVE).with(member(memberId)))
                .andExpect(status().isOk())
                .andExpect(
                        content()
                                .json(
                                        """
                                        {"data":{"items":[
                                          {"id":%d,"type":"SERVICE","version":"2.0","required":true,
                                           "contentUrl":"https://example.com/2.0"},
                                          {"id":%d,"type":"PRIVACY","version":"1.0","required":true,
                                           "contentUrl":"https://example.com/1.0"},
                                          {"id":%d,"type":"MARKETING","version":"1.0","required":false,
                                           "contentUrl":"https://example.com/1.0"}
                                        ]}}
                                        """
                                                .formatted(service, privacy, marketing),
                                        JsonCompareMode.LENIENT))
                .andExpect(jsonPath("$.data.items.length()").value(3))
                .andExpect(jsonPath("$.data.items[0].type").value("SERVICE"))
                .andExpect(jsonPath("$.data.items[2].type").value("MARKETING"));
    }

    @Test
    @DisplayName("동의를 저장하고, 다시 보내면 마지막 값으로 바뀐다")
    void agree() throws Exception {
        assertThat(termsQueryService.hasAgreedToRequired(memberId)).isFalse();

        agree(body(service, true, privacy, true, marketing, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiredTermsAgreed").value(true));
        assertThat(termsQueryService.hasAgreedToRequired(memberId)).isTrue();
        assertThat(agreed(marketing)).containsExactly(false);

        jdbc.sql("UPDATE member_terms_agreement SET agreed_at = now() - interval '1 day'").update();
        agree(body(service, true, privacy, true, marketing, true)).andExpect(status().isOk());
        assertThat(agreed(marketing)).containsExactly(true);
        // 값이 바뀐 약관만 동의한 시각이 바뀐다.
        assertThat(
                        jdbc.sql(
                                        """
                                        SELECT terms_id FROM member_terms_agreement
                                        WHERE agreed_at > now() - interval '1 hour'
                                        """)
                                .query(Long.class)
                                .list())
                .containsExactly(marketing);
    }

    @Test
    @DisplayName("필수 약관에 하나라도 동의하지 않으면 아무것도 저장하지 않는다")
    void requiredMissing() throws Exception {
        for (String body :
                List.of(
                        body(service, true, privacy, false, marketing, true),
                        body(service, true, marketing, true))) {
            agree(body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MEMBER_REQUIRED_TERMS_MISSING"));
        }
        assertThat(agreed(service)).isEmpty();
    }

    @Test
    @DisplayName("시행 중인 필수 약관이 없으면 로그인 응답과 같이 false를 준다")
    void noRequired() throws Exception {
        jdbc.sql("DELETE FROM terms WHERE required").update();

        agree(body(marketing, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiredTermsAgreed").value(false));
        assertThat(agreed(marketing)).containsExactly(true);
    }

    @Test
    @DisplayName("지난 버전, 시행 전, 없는 약관이면 404이고 아무것도 저장하지 않는다")
    void notActive() throws Exception {
        for (long termsId : List.of(oldService, nextPrivacy, 0L)) {
            agree(body(service, true, privacy, true, termsId, true))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("TERMS_NOT_FOUND"));
        }
        assertThat(agreed(service)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"agreements\":[]}",
                "{\"agreements\":[null]}",
                "{\"agreements\":[{\"agreed\":true}]}",
                "{\"agreements\":[{\"termsId\":1}]}"
            })
    @DisplayName("목록이 비었거나 형식이 틀리면 400이다")
    void invalid(String body) throws Exception {
        agree(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @Test
    @DisplayName("로그인하지 않았거나 탈퇴한 회원이면 401이다")
    void unauthorized() throws Exception {
        String body = body(service, true, privacy, true);
        mockMvc.perform(get(ACTIVE)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(AGREE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();
        agree(body)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    private ResultActions agree(String body) throws Exception {
        return mockMvc.perform(
                post(AGREE)
                        .with(member(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private static RequestPostProcessor member(long memberId) {
        return jwt().jwt(token -> token.subject(String.valueOf(memberId)));
    }

    /** 약관 번호와 동의 여부를 번갈아 받는다. */
    private static String body(Object... idAndAgreed) {
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < idAndAgreed.length; i += 2) {
            items.append(i == 0 ? "" : ",")
                    .append(
                            "{\"termsId\":%s,\"agreed\":%s}"
                                    .formatted(idAndAgreed[i], idAndAgreed[i + 1]));
        }
        return "{\"agreements\":[" + items + "]}";
    }

    private List<Boolean> agreed(long termsId) {
        return jdbc.sql(
                        "SELECT agreed FROM member_terms_agreement WHERE member_id = ? AND terms_id = ?")
                .params(memberId, termsId)
                .query(Boolean.class)
                .list();
    }

    private long terms(String type, String version, boolean required, String effectiveFromNow) {
        return jdbc.sql(
                        """
                        INSERT INTO terms (type, version, required, content_url, effective_at)
                        VALUES (?, ?, ?, ?, now() + ?::interval) RETURNING id
                        """)
                .params(type, version, required, "https://example.com/" + version, effectiveFromNow)
                .query(Long.class)
                .single();
    }
}
