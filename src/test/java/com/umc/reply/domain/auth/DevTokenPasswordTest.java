package com.umc.reply.domain.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.auth.controller.DevTokenController;
import com.umc.reply.global.security.AccessTokenProvider;
import com.umc.reply.global.security.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@ActiveProfiles("dev")
@WebMvcTest(
        controllers = DevTokenController.class,
        properties = {
            "JWT_SECRET=dev-test-secret-dev-test-secret-dev",
            "DEV_TOKEN_PASSWORD=team-password"
        })
@Import({SecurityConfig.class, AccessTokenProvider.class})
class DevTokenPasswordTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @DisplayName("dev에서 비밀번호가 맞으면 토큰을 받는다")
    void correctPassword() throws Exception {
        request("{\"memberId\":1,\"password\":\"team-password\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"memberId\":1}",
                "{\"memberId\":1,\"password\":\"\"}",
                "{\"memberId\":1,\"password\":\"wrong\"}"
            })
    @DisplayName("dev에서 비밀번호가 없거나 틀리면 403 응답을 받는다")
    void wrongPassword(String body) throws Exception {
        request(body)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMON_FORBIDDEN"));
    }

    @Nested
    @TestPropertySource(properties = "DEV_TOKEN_PASSWORD=")
    class NotConfigured {

        @ParameterizedTest
        @ValueSource(strings = {"{\"memberId\":1}", "{\"memberId\":1,\"password\":\"\"}"})
        @DisplayName("dev에 비밀번호를 설정하지 않으면 아무도 토큰을 받을 수 없다")
        void rejectAll(String body) throws Exception {
            request(body).andExpect(status().isForbidden());
        }
    }

    private ResultActions request(String body) throws Exception {
        return mockMvc.perform(
                post("/api/v1/dev/token").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
