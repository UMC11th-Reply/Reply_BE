package com.umc.reply.domain.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.auth.controller.DevTokenController;
import com.umc.reply.global.security.AccessTokenProvider;
import com.umc.reply.global.security.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@ActiveProfiles("prod")
@WebMvcTest(
        controllers = DevTokenController.class,
        properties = "reply.jwt.secret=prod-test-secret-prod-test-secret-prod")
@Import({SecurityConfig.class, AccessTokenProvider.class})
class DevTokenProdTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @DisplayName("운영 환경에는 개발용 토큰 API가 없다")
    void notFoundInProd() throws Exception {
        // when & then
        mockMvc.perform(
                        post("/api/v1/dev/token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"memberId\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMON_NOT_FOUND"));
    }
}
