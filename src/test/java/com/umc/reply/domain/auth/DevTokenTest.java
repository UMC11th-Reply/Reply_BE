package com.umc.reply.domain.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.umc.reply.domain.auth.controller.DevTokenController;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.AccessTokenProvider;
import com.umc.reply.global.security.LoginMemberId;
import com.umc.reply.global.security.SecurityConfig;
import java.time.Instant;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@ActiveProfiles("local")
@WebMvcTest(DevTokenController.class)
@Import({SecurityConfig.class, AccessTokenProvider.class, DevTokenTest.SampleController.class})
class DevTokenTest {

    private static final String FORGING_SECRET = "forged-secret-forged-secret-forged-secret";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtEncoder jwtEncoder;

    @ParameterizedTest
    @ValueSource(longs = {1, 2})
    @DisplayName("개발용 토큰으로 요청하면 그 회원 번호로 처리된다")
    void devToken(long memberId) throws Exception {
        // given
        String body =
                mockMvc.perform(
                                post("/api/v1/dev/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"memberId\":" + memberId + "}"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String token = JsonPath.read(body, "$.data.accessToken");

        // when & then
        mockMvc.perform(get("/test/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(memberId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"memberId\":0}"})
    @DisplayName("회원 번호가 없거나 1보다 작으면 400 응답을 받는다")
    void invalidMemberId(String body) throws Exception {
        // when & then
        mockMvc.perform(
                        post("/api/v1/dev/token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @Test
    @DisplayName("만료된 토큰은 AUTH_TOKEN_EXPIRED 응답을 받는다")
    void expiredToken() throws Exception {
        // given
        String token = tokenExpiringAt(jwtEncoder, Instant.now().minusSeconds(5));

        // when & then
        mockMvc.perform(get("/test/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_TOKEN_EXPIRED"));
    }

    @Test
    @DisplayName("다른 키로 서명한 토큰은 COMMON_UNAUTHORIZED 응답을 받는다")
    void forgedToken() throws Exception {
        // given
        SecurityConfig config = new SecurityConfig(null);
        JwtEncoder forger = config.jwtEncoder(config.jwtSecretKey(FORGING_SECRET));
        String token = tokenExpiringAt(forger, Instant.now().plusSeconds(60));

        // when & then
        mockMvc.perform(get("/test/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("32바이트보다 짧은 비밀키는 거부한다")
    void shortSecret() {
        // when & then
        assertThatThrownBy(() -> new SecurityConfig(null).jwtSecretKey("short"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("만료된 토큰이 붙어 있어도 개발용 토큰을 새로 받는다")
    void devTokenWithExpiredToken() throws Exception {
        // given
        String token = tokenExpiringAt(jwtEncoder, Instant.now().minusSeconds(5));

        // when & then
        mockMvc.perform(
                        post("/api/v1/dev/token")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"memberId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
    @DisplayName("회원 번호가 없거나 숫자가 아닌 토큰은 COMMON_UNAUTHORIZED 응답을 받는다")
    void invalidSubject() throws Exception {
        Instant later = Instant.now().plusSeconds(60);

        expectUnauthorized(token(jwtEncoder, claims -> claims.subject("abc").expiresAt(later)));
        expectUnauthorized(token(jwtEncoder, claims -> claims.expiresAt(later)));
    }

    @Test
    @DisplayName("만료 시각이 없는 토큰은 COMMON_UNAUTHORIZED 응답을 받는다")
    void missingExpiration() throws Exception {
        expectUnauthorized(token(jwtEncoder, claims -> claims.subject("1")));
    }

    @Test
    @DisplayName("아직 쓸 수 없는 토큰은 만료가 아니라 COMMON_UNAUTHORIZED 응답을 받는다")
    void notStarted() throws Exception {
        Instant now = Instant.now();

        expectUnauthorized(
                token(
                        jwtEncoder,
                        claims ->
                                claims.subject("1")
                                        .notBefore(now.plusSeconds(60))
                                        .expiresAt(now.plusSeconds(120))));
    }

    private void expectUnauthorized(String token) throws Exception {
        mockMvc.perform(get("/test/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    private String tokenExpiringAt(JwtEncoder encoder, Instant expiresAt) {
        return token(
                encoder,
                claims ->
                        claims.subject("1")
                                .issuedAt(expiresAt.minusSeconds(3600))
                                .expiresAt(expiresAt));
    }

    private String token(JwtEncoder encoder, Consumer<JwtClaimsSet.Builder> customizer) {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder();
        customizer.accept(claims);
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    @RestController
    static class SampleController {

        @GetMapping("/test/me")
        ApiResponse<Long> me(@LoginMemberId long memberId) {
            return ApiResponse.ok(memberId);
        }
    }
}
