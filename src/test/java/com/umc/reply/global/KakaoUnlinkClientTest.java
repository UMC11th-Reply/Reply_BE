package com.umc.reply.global;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import com.umc.reply.global.external.social.KakaoUnlinkClient;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;

class KakaoUnlinkClientTest {

    private final List<String> requests = new ArrayList<>();
    private HttpServer server;
    private String url;
    private int status = 200;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext(
                "/unlink",
                exchange -> {
                    requests.add(
                            exchange.getRequestHeaders().getFirst("Authorization")
                                    + " "
                                    + new String(exchange.getRequestBody().readAllBytes()));
                    exchange.sendResponseHeaders(status, -1);
                    exchange.close();
                });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort() + "/unlink";
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    @DisplayName("어드민 키와 회원 번호를 보내고, 실패하면 예외를 낸다")
    void unlink() {
        KakaoUnlinkClient client = new KakaoUnlinkClient("test-key", url);
        client.unlink("123");
        assertThat(requests)
                .containsExactly("KakaoAK test-key target_id_type=user_id&target_id=123");

        status = 400;
        assertThatThrownBy(() -> client.unlink("123")).isInstanceOf(RestClientException.class);
    }

    @Test
    @DisplayName("어드민 키가 없으면 부르지 않는다")
    void noKey() {
        new KakaoUnlinkClient("", url).unlink("123");
        assertThat(requests).isEmpty();
    }
}
