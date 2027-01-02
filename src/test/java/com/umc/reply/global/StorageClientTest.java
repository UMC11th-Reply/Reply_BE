package com.umc.reply.global;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import com.umc.reply.global.external.storage.PresignedUpload;
import com.umc.reply.global.external.storage.StorageClient;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.UriComponentsBuilder;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** 저장소 대신 HEAD 요청에 정해진 상태로 답하는 서버를 쓴다. */
class StorageClientTest {

    private static final Map<String, Integer> STATUS_BY_PATH =
            Map.of("/bucket/uploaded.png", 200, "/bucket/forbidden.png", 403);

    private static HttpServer server;
    private static StorageClient storageClient;

    @BeforeAll
    static void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext(
                "/",
                exchange -> {
                    int status =
                            STATUS_BY_PATH.getOrDefault(exchange.getRequestURI().getPath(), 404);
                    exchange.sendResponseHeaders(status, -1);
                    exchange.close();
                });
        server.start();
        System.setProperty("aws.accessKeyId", "test");
        System.setProperty("aws.secretAccessKey", "test");
        System.setProperty(
                "aws.endpointUrlS3", "http://127.0.0.1:" + server.getAddress().getPort());
        storageClient = new StorageClient("bucket", "ap-northeast-2");
    }

    @AfterAll
    static void tearDown() {
        System.clearProperty("aws.accessKeyId");
        System.clearProperty("aws.secretAccessKey");
        System.clearProperty("aws.endpointUrlS3");
        server.stop(0);
    }

    @Test
    @DisplayName("형식과 크기까지 서명한 10분짜리 업로드 주소를 만든다")
    void presignUpload() {
        // when
        PresignedUpload upload =
                storageClient.presignUpload(
                        "feedback/1/a.png", "image/png", 125000, Duration.ofMinutes(10));

        // then
        var url = UriComponentsBuilder.fromUriString(upload.url()).build();
        assertThat(url.getPath()).isEqualTo("/bucket/feedback/1/a.png");
        assertThat(url.getQueryParams().getFirst("X-Amz-Expires")).isEqualTo("600");
        assertThat(url.getQueryParams().getFirst("X-Amz-SignedHeaders"))
                .isEqualTo("content-length%3Bcontent-type%3Bhost");
        assertThat(upload.expiresAt())
                .isBetween(Instant.now().plusSeconds(590), Instant.now().plusSeconds(600));
    }

    @Test
    @DisplayName("10분 동안 볼 수 있는 조회 주소를 만든다")
    void presignDownload() {
        var url =
                UriComponentsBuilder.fromUriString(
                                storageClient.presignDownload(
                                        "feedback/1/a.png", Duration.ofMinutes(10)))
                        .build();

        assertThat(url.getPath()).isEqualTo("/bucket/feedback/1/a.png");
        assertThat(url.getQueryParams().getFirst("X-Amz-Expires")).isEqualTo("600");
        assertThat(url.getQueryParams().getFirst("X-Amz-SignedHeaders")).isEqualTo("host");
    }

    @Test
    @DisplayName("올린 파일은 있고, 올리지 않은 파일은 없다고 답한다")
    void exists() {
        assertThat(storageClient.exists("uploaded.png")).isTrue();
        assertThat(storageClient.exists("missing.png")).isFalse();
    }

    @Test
    @DisplayName("저장소 권한 오류는 없는 파일로 여기지 않는다")
    void forbidden() {
        assertThatThrownBy(() -> storageClient.exists("forbidden.png"))
                .isInstanceOf(S3Exception.class);
    }
}
