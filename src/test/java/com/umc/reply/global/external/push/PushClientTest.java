package com.umc.reply.global.external.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.skyscreamer.jsonassert.JSONAssert.assertEquals;

import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseOptions;
import java.io.IOException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.Resource;

/** FCM 대신 기기 토큰에 따라 정해진 답을 주는 연결을 쓴다. */
@ExtendWith(OutputCaptureExtension.class)
class PushClientTest {

    private static final String URL =
            "https://fcm.googleapis.com/v1/projects/reply-test/messages:send";

    private final Queue<String> requests = new ConcurrentLinkedQueue<>();
    private PushClient pushClient;

    @BeforeEach
    void setUp() {
        pushClient = createClient();
    }

    @AfterEach
    void tearDown() {
        pushClient.close();
    }

    @Test
    @DisplayName("제목과 내용, 화면 이동에 쓰는 값을 기기로 보낸다")
    void send() throws Exception {
        // when
        List<String> unregistered =
                pushClient.send(
                        List.of(
                                new PushMessage(
                                        "device-ok",
                                        "12월 리포트가 도착했어요",
                                        "한 달 동안 받은 칭찬과 아쉬운 점을 확인해 보세요",
                                        Map.of(
                                                "notificationId", "7",
                                                "type", "MONTHLY_REPORT",
                                                "target", "{\"yearMonth\":\"2026-12\"}"))));

        // then
        assertThat(unregistered).isEmpty();
        assertThat(requests).hasSize(1);
        assertEquals(
                """
                {"message":{
                  "token":"device-ok",
                  "notification":{
                    "title":"12월 리포트가 도착했어요",
                    "body":"한 달 동안 받은 칭찬과 아쉬운 점을 확인해 보세요"},
                  "data":{
                    "notificationId":"7",
                    "type":"MONTHLY_REPORT",
                    "target":"{\\"yearMonth\\":\\"2026-12\\"}"},
                  "apns":{"payload":{"aps":{"sound":"default"}}}}}
                """,
                requests.peek(),
                true);
    }

    @Test
    @DisplayName("없어진 기기의 토큰만 돌려주고, 로그에는 토큰을 남기지 않는다")
    void unregistered(CapturedOutput output) {
        // when
        List<String> unregistered =
                pushClient.send(
                        messages("device-ok", "device-gone", "device-invalid", "device-other-app"));

        // then
        assertThat(unregistered).containsExactly("device-gone");
        assertThat(output)
                .contains("{INVALID_ARGUMENT=1, SENDER_ID_MISMATCH=1, UNREGISTERED=1}")
                .doesNotContain("device-");
    }

    @Test
    @DisplayName("한 번에 보낼 수 있는 500개를 넘으면 나눠서 모두 보낸다")
    void moreThanLimit() {
        // given
        List<PushMessage> messages =
                IntStream.rangeClosed(1, 501)
                        .mapToObj(i -> message(i == 501 ? "device-gone" : "device-ok"))
                        .toList();

        // when & then
        assertThat(pushClient.send(messages)).containsExactly("device-gone");
        assertThat(requests).hasSize(501);
    }

    @Test
    @DisplayName("서비스 계정 키를 넣지 않은 서버는 보낼 준비가 되지 않은 것으로 본다")
    void notReady() throws Exception {
        assertThat(pushClient.isReady()).isTrue();
        assertThat(new PushClient((Resource) null).isReady()).isFalse();
    }

    @Test
    @DisplayName("한 JVM에서 서버를 여러 번 켜고 꺼도 서로 방해하지 않는다")
    void severalClients() {
        createClient().close();

        assertThat(pushClient.send(messages("device-gone"))).containsExactly("device-gone");
    }

    @Test
    @DisplayName("기기 토큰은 글자로 바꿔도 드러나지 않는다")
    void hideToken() {
        assertThat(message("device-ok")).hasToString("PushMessage[]");
    }

    private PushClient createClient() {
        AccessToken accessToken =
                new AccessToken("access-token", Date.from(Instant.now().plusSeconds(3600)));
        return new PushClient(
                FirebaseOptions.builder()
                        .setCredentials(GoogleCredentials.create(accessToken))
                        .setProjectId("reply-test")
                        .setHttpTransport(new FakeFcm())
                        .build());
    }

    private static List<PushMessage> messages(String... tokens) {
        return List.of(tokens).stream().map(PushClientTest::message).toList();
    }

    private static PushMessage message(String token) {
        return new PushMessage(token, "제목", null, Map.of());
    }

    private class FakeFcm extends MockHttpTransport {

        @Override
        public LowLevelHttpRequest buildRequest(String method, String url) {
            assertThat(method + " " + url).isEqualTo("POST " + URL);
            return new MockLowLevelHttpRequest(url) {
                @Override
                public LowLevelHttpResponse execute() throws IOException {
                    String body = getContentAsString();
                    requests.add(body);
                    if (body.contains("device-gone")) {
                        return error(404, "NOT_FOUND", "UNREGISTERED");
                    }
                    if (body.contains("device-invalid")) {
                        return error(400, "INVALID_ARGUMENT", "INVALID_ARGUMENT");
                    }
                    if (body.contains("device-other-app")) {
                        return error(403, "PERMISSION_DENIED", "SENDER_ID_MISMATCH");
                    }
                    return response(200, "{\"name\":\"projects/reply-test/messages/1\"}");
                }
            };
        }

        private LowLevelHttpResponse error(int status, String name, String code) {
            return response(
                    status,
                    """
                    {"error":{"code":%d,"message":"오류","status":"%s","details":[
                      {"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError","errorCode":"%s"}]}}
                    """
                            .formatted(status, name, code));
        }

        private LowLevelHttpResponse response(int status, String body) {
            return new MockLowLevelHttpResponse()
                    .setStatusCode(status)
                    .setContentType("application/json; charset=UTF-8")
                    .setContent(body);
        }
    }
}
