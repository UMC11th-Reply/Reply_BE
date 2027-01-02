package com.umc.reply.global.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.domain.auth.exception.AuthErrorCode;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.external.social.SocialTokenVerifier;
import com.umc.reply.global.security.Sha256;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** 가짜 공개키 서버로 Apple·카카오의 로그인 증명 확인을 검사한다. */
class SocialTokenVerifierTest {

    private static final String NONCE = "test-nonce";

    private static HttpServer server;
    private static RSAKey key;
    private static String keyUrl;

    @BeforeAll
    static void startKeyServer() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("test").generate();
        byte[] body = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext(
                "/keys",
                exchange -> {
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
        server.createContext(
                "/broken",
                exchange -> {
                    exchange.sendResponseHeaders(500, -1);
                    exchange.close();
                });
        server.start();
        keyUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stopKeyServer() {
        server.stop(0);
    }

    @ParameterizedTest
    @EnumSource(SocialProvider.class)
    @DisplayName("우리 앱에 준 증명이면 소셜 회원 번호를 돌려준다")
    void valid(SocialProvider provider) throws Exception {
        String token = token(provider, key, claims -> {});

        assertThat(verifier("/keys").verify(provider, token, NONCE)).isEqualTo("social-1");
    }

    @ParameterizedTest
    @EnumSource(SocialProvider.class)
    @DisplayName("다른 앱, 다른 발급자, 만료, 다른 nonce, 회원 번호 없는 증명은 거절한다")
    void invalidClaims(SocialProvider provider) throws Exception {
        Date past = Date.from(Instant.now().minusSeconds(600));

        expectInvalid(provider, token(provider, key, claims -> claims.audience("other-app")));
        expectInvalid(provider, token(provider, key, claims -> claims.issuer("https://other")));
        expectInvalid(provider, token(provider, key, claims -> claims.expirationTime(past)));
        expectInvalid(provider, token(provider, key, claims -> claims.expirationTime(null)));
        expectInvalid(provider, token(provider, key, claims -> claims.claim("nonce", "other")));
        expectInvalid(provider, token(provider, key, claims -> claims.claim("nonce", null)));
        expectInvalid(provider, token(provider, key, claims -> claims.subject(null)));
    }

    @Test
    @DisplayName("한 소셜의 증명을 다른 소셜로 보내면 거절한다")
    void otherProvider() throws Exception {
        expectInvalid(SocialProvider.APPLE, token(SocialProvider.KAKAO, key, claims -> {}));
        expectInvalid(SocialProvider.KAKAO, token(SocialProvider.APPLE, key, claims -> {}));
    }

    @Test
    @DisplayName("다른 키로 서명했거나 형식이 틀린 증명은 거절한다")
    void forged() throws Exception {
        RSAKey other = new RSAKeyGenerator(2048).keyID("test").generate();

        expectInvalid(SocialProvider.KAKAO, token(SocialProvider.KAKAO, other, claims -> {}));
        expectInvalid(SocialProvider.KAKAO, "not-a-token");
    }

    @Test
    @DisplayName("공개키 서버에 문제가 있거나 앱 번호가 없으면 503으로 구분한다")
    void unavailable() throws Exception {
        String token = token(SocialProvider.KAKAO, key, claims -> {});

        expectError(verifier("/broken"), token, AuthErrorCode.SOCIAL_UNAVAILABLE);
        expectError(
                new SocialTokenVerifier("", "a", keyUrl, "", "k", keyUrl),
                token,
                AuthErrorCode.SOCIAL_UNAVAILABLE);
    }

    private SocialTokenVerifier verifier(String path) {
        return new SocialTokenVerifier(
                "APPLE-app",
                "https://APPLE",
                keyUrl + path,
                "KAKAO-app",
                "https://KAKAO",
                keyUrl + path);
    }

    private void expectInvalid(SocialProvider provider, String token) {
        assertThatThrownBy(() -> verifier("/keys").verify(provider, token, NONCE))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode())
                                        .isEqualTo(AuthErrorCode.SOCIAL_TOKEN_INVALID));
    }

    private void expectError(SocialTokenVerifier verifier, String token, AuthErrorCode code) {
        assertThatThrownBy(() -> verifier.verify(SocialProvider.KAKAO, token, NONCE))
                .isInstanceOfSatisfying(
                        BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(code));
    }

    private String token(
            SocialProvider provider, RSAKey signingKey, Consumer<JWTClaimsSet.Builder> customizer)
            throws Exception {
        JWTClaimsSet.Builder claims =
                new JWTClaimsSet.Builder()
                        .subject("social-1")
                        .issuer("https://" + provider)
                        .audience(provider + "-app")
                        .claim(
                                "nonce",
                                provider == SocialProvider.APPLE ? Sha256.hex(NONCE) : NONCE)
                        .expirationTime(Date.from(Instant.now().plusSeconds(600)));
        customizer.accept(claims);
        SignedJWT jwt =
                new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(),
                        claims.build());
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }
}
