package com.umc.reply.global.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.sun.net.httpserver.HttpServer;
import com.umc.reply.global.external.ad.AdMobKeyClient;
import com.umc.reply.global.external.ad.AdMobReward;
import com.umc.reply.global.external.ad.AdMobVerifier;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class AdMobVerifierTest {

    private static final String CONTENT =
            "ad_network=1&ad_unit=123&reward_amount=5&reward_item=reply"
                    + "&timestamp=1798433100000&transaction_id=abc&user_id=1";
    private static final long KEY_ID = 3335741209L;

    private final AtomicInteger fetchCount = new AtomicInteger();
    private final Clock clock = mock(Clock.class);
    private Instant now = Instant.parse("2026-12-30T03:00:00Z");
    private KeyPair keyPair;
    private HttpServer keyServer;
    private volatile long publishedKeyId = KEY_ID;
    private volatile int keyServerStatus = 200;
    private AdMobVerifier verifier;

    @BeforeEach
    void setUp() throws Exception {
        keyPair = newKeyPair();
        given(clock.instant()).willAnswer(invocation -> now);
        keyServer =
                HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        keyServer.createContext(
                "/",
                exchange -> {
                    fetchCount.incrementAndGet();
                    byte[] body = keysJson().getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(keyServerStatus, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
        keyServer.start();
        String url = "http://127.0.0.1:" + keyServer.getAddress().getPort() + "/keys.json";
        verifier = new AdMobVerifier(new AdMobKeyClient(url, clock));
    }

    @AfterEach
    void tearDown() {
        keyServer.stop(0);
    }

    @Test
    @DisplayName("서명이 맞으면 광고 단위, 거래 번호, 회원 번호를 돌려준다")
    void valid() throws Exception {
        assertThat(verifier.verify(signed(CONTENT, CONTENT)))
                .contains(new AdMobReward("123", "abc", "1"));
    }

    @Test
    @DisplayName("한글이 퍼센트 인코딩돼 와도 푼 글로 서명을 확인한다")
    void encoded() throws Exception {
        // given
        String decoded = CONTENT.replace("reward_item=reply", "reward_item=답글");
        String raw =
                CONTENT.replace(
                        "reward_item=reply",
                        "reward_item=" + URLEncoder.encode("답글", StandardCharsets.UTF_8));

        // when & then
        assertThat(verifier.verify(signed(raw, decoded))).isPresent();
    }

    @Test
    @DisplayName("회원 번호 없이 온 콜백은 null로 돌려준다")
    void withoutUserId() throws Exception {
        String content = CONTENT.replace("&user_id=1", "");
        assertThat(verifier.verify(signed(content, content)))
                .contains(new AdMobReward("123", "abc", null));
    }

    @Test
    @DisplayName("값을 바꾸거나 뒤에 덧붙이거나 다른 키로 서명하면 받지 않는다")
    void forged() throws Exception {
        String valid = signed(CONTENT, CONTENT);
        assertThat(verifier.verify(valid.replace("user_id=1", "user_id=2"))).isEmpty();
        assertThat(verifier.verify(valid + "&user_id=2")).isEmpty();

        KeyPair savedKeyPair = keyPair;
        keyPair = newKeyPair();
        String forged = signed(CONTENT, CONTENT);
        keyPair = savedKeyPair;
        assertThat(verifier.verify(forged)).isEmpty();
    }

    @Test
    @DisplayName("앱이 넣은 값에 거래 번호를 숨기면 받지 않는다")
    void hiddenTransactionId() throws Exception {
        // given
        String decoded =
                "ad_unit=123&custom_data=a&transaction_id=fake&transaction_id=abc&user_id=1";

        // when & then
        assertThat(verifier.verify(signed(decoded, decoded))).isEmpty();
        assertThat(
                        verifier.verify(
                                signed(
                                        decoded.replace(
                                                "a&transaction_id=fake",
                                                "a%26transaction_id%3Dfake"),
                                        decoded)))
                .isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "a=1",
                "a=1&signature=!!&key_id=3335741209",
                "a=1&signature=AAAA&key_id=3335741209",
                "a=1&signature=AAAA&key_id=abc",
                "a=%zz&signature=AAAA&key_id=1"
            })
    @DisplayName("형식이 틀린 요청은 받지 않는다")
    void malformed(String query) {
        assertThat(verifier.verify(query)).isEmpty();
    }

    @Test
    @DisplayName("캐시 직후 교체된 키도 콜백 재전송 중에 한 번만 갱신한다")
    void rotatedKey() throws Exception {
        assertThat(verifier.verify(signed(CONTENT, CONTENT))).isPresent();
        keyPair = newKeyPair();
        publishedKeyId = KEY_ID + 1;
        String rotated =
                signed(CONTENT, CONTENT).replace("key_id=" + KEY_ID, "key_id=" + publishedKeyId);
        assertThat(verifier.verify(rotated)).isEmpty();
        for (int i = 0; i < 5; i++) {
            now = now.plusSeconds(1);
            if (verifier.verify(rotated).isPresent()) break;
        }
        assertThat(verifier.verify(rotated)).isPresent();
        assertThat(fetchCount).hasValue(2);
    }

    @Test
    @DisplayName("공개 키는 24시간 동안 다시 받지 않고, 모르는 키 번호는 3초에 한 번만 다시 받는다")
    void cache() throws Exception {
        String valid = signed(CONTENT, CONTENT);
        String unknownKey = valid.replace("key_id=" + KEY_ID, "key_id=1");

        verifier.verify(valid);
        verifier.verify(valid);
        verifier.verify(unknownKey);
        assertThat(fetchCount).hasValue(1);

        now = now.plusSeconds(3);
        verifier.verify(unknownKey);
        verifier.verify(unknownKey);
        assertThat(fetchCount).hasValue(2);

        now = now.plus(Duration.ofHours(24));
        verifier.verify(valid);
        assertThat(fetchCount).hasValue(3);
    }

    @Test
    @DisplayName("공개 키를 못 받으면 오류를 내서 다시 보내게 하고, 0.5초 동안은 다시 받지 않는다")
    void keyServerDown() throws Exception {
        String valid = signed(CONTENT, CONTENT);
        keyServerStatus = 503;
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> verifier.verify(valid)).isInstanceOf(RuntimeException.class);
        }
        assertThat(fetchCount).hasValue(1);

        keyServerStatus = 200;
        now = now.plusMillis(500);
        assertThat(verifier.verify(valid)).isPresent();
    }

    private String signed(String rawContent, String signedContent) throws Exception {
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(keyPair.getPrivate());
        signer.update(signedContent.getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign());
        return rawContent + "&signature=" + signature + "&key_id=" + KEY_ID;
    }

    private String keysJson() {
        String base64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
        return "{\"keys\":[{\"keyId\":%d,\"pem\":\"-\",\"base64\":\"%s\"}]}"
                .formatted(publishedKeyId, base64);
    }

    private static KeyPair newKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }
}
