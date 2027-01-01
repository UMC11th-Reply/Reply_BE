package com.umc.reply.global.external.llm;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.port.ReplyModel.Input;
import com.umc.reply.domain.generation.port.ReplyModel.Situation;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class PolishSchemaTest {
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "케이크는 맛있었는데 상자가 눌려서 모양이 망가졌어요.")
    void onlyClassifiesWhenReviewIsPresent(String review) throws Exception {
        var mapper = JsonMapper.builder().build();
        var sent = new AtomicReference<JsonNode>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/",
                exchange -> {
                    try (exchange) {
                        sent.set(mapper.readTree(exchange.getRequestBody().readAllBytes()));
                        String result =
                                """
                                {"situationUncertain":false,"causes":[],"urgentReasons":[],"noticeIndexes":[],
                                 "answer":{"situation":%s,"first":{"strategy":null,"content":"죄송합니다.","warnings":[]}}}
                                """
                                        .formatted(review == null ? "null" : "\"COMPLAINT\"");
                        byte[] body =
                                mapper.writeValueAsBytes(
                                        Map.of(
                                                "stop_reason",
                                                "end_turn",
                                                "content",
                                                List.of(Map.of("type", "text", "text", result))));
                        exchange.sendResponseHeaders(200, body.length);
                        exchange.getResponseBody().write(body);
                    }
                });
        server.start();
        try {
            var endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            var model =
                    new AnthropicReplyModel(
                            mapper, "test", "test", endpoint, Duration.ofSeconds(3));
            var input =
                    new Input(
                            review,
                            "상자가 눌려서 죄송해요",
                            null,
                            Tone.POLITE,
                            null,
                            null,
                            null,
                            null,
                            null,
                            List.of(),
                            List.of(),
                            List.of(),
                            List.of());
            assertThat(model.generate(input).situation())
                    .isEqualTo(review == null ? null : Situation.COMPLAINT);
            var schema = sent.get().at("/output_config/format/schema");
            var answer = schema.at(schema.at("/properties/answer/$ref").asString().substring(1));
            var field = answer.at("/properties/situation");
            assertThat(field.path("type").asString()).isEqualTo(review == null ? "null" : "string");
            if (review != null)
                assertThat(field.get("enum")).isEqualTo(mapper.valueToTree(Situation.values()));
        } finally {
            server.stop(0);
        }
    }
}
