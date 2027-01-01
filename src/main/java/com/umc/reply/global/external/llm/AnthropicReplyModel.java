package com.umc.reply.global.external.llm;

import static com.umc.reply.domain.generation.exception.GenerationErrorCode.*;

import com.umc.reply.domain.generation.port.ReplyModel;
import com.umc.reply.global.exception.BusinessException;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Slf4j
@Component
public class AnthropicReplyModel implements ReplyModel {
    private final HttpClient client =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final URI endpoint;
    private final String apiKey;
    private final String model;
    private final Duration timeout;
    private final JsonMapper mapper;
    private final String system;
    private final JsonNode schema;
    private final JsonNode polishWithReview;
    private final JsonNode polishWithoutReview;

    // 외부 응답에서 세 개의 필수 필드를 받아 기존 API의 후보 배열로 변환한다.
    private record Answer(Situation situation, Draft first, Draft second, Draft third) {}

    private record Output(
            Boolean situationUncertain,
            List<Cause> causes,
            List<Urgency> urgentReasons,
            List<Integer> noticeIndexes,
            Answer answer) {
        Result toResult() {
            var drafts =
                    answer.second() == null && answer.third() == null
                            ? List.of(answer.first())
                            : List.of(answer.first(), answer.second(), answer.third());
            return new Result(
                    answer.situation(),
                    situationUncertain,
                    causes,
                    urgentReasons,
                    drafts,
                    noticeIndexes);
        }
    }

    @Autowired
    public AnthropicReplyModel(
            JsonMapper mapper,
            @Value("${ANTHROPIC_API_KEY:}") String key,
            @Value("${ANTHROPIC_MODEL:claude-haiku-4-5-20251001}") String model)
            throws IOException {
        this(
                mapper,
                key,
                model,
                URI.create("https://api.anthropic.com/v1/messages"),
                Duration.ofSeconds(8));
    }

    AnthropicReplyModel(JsonMapper mapper, String key, String model, URI endpoint, Duration timeout)
            throws IOException {
        this.mapper = mapper;
        this.apiKey = key.strip();
        this.model = model;
        this.endpoint = endpoint;
        this.timeout = timeout;
        this.system =
                new ClassPathResource("generation/system.txt")
                        .getContentAsString(StandardCharsets.UTF_8);
        this.schema =
                mapper.readTree(
                        new ClassPathResource("generation/result.json").getContentAsByteArray());
        this.polishWithReview = schema.deepCopy();
        ((ObjectNode) polishWithReview.get("properties"))
                .putObject("answer")
                .put("$ref", "#/$defs/polishedAnswer");
        // 고객 리뷰가 있을 때만 상황 분류를 요구한다. 초안만 있으면 null로 고정한다.
        this.polishWithoutReview = polishWithReview.deepCopy();
        ((ObjectNode) polishWithoutReview.at("/$defs/polishedAnswer/properties"))
                .putObject("situation")
                .put("type", "null");
    }

    private JsonNode schemaFor(Input input) {
        if (input.text() == null) return schema;
        return input.review() == null ? polishWithoutReview : polishWithReview;
    }

    @Override
    public void ensureConfigured() {
        if (apiKey.isEmpty() || model.isBlank()) throw new BusinessException(UNAVAILABLE);
    }

    @Override
    public Result generate(Input input) {
        ensureConfigured();
        String stage = "REQUEST";
        try {
            var payload =
                    Map.of(
                            "model",
                            model,
                            "max_tokens",
                            1200,
                            "system",
                            system,
                            "messages",
                            List.of(
                                    Map.of(
                                            "role",
                                            "user",
                                            "content",
                                            mapper.writeValueAsString(input))),
                            "output_config",
                            Map.of(
                                    "format",
                                    Map.of("type", "json_schema", "schema", schemaFor(input))));
            var request =
                    HttpRequest.newBuilder(endpoint)
                            .timeout(timeout)
                            .header("x-api-key", apiKey)
                            .header("anthropic-version", "2023-06-01")
                            .header("Content-Type", "application/json")
                            .POST(
                                    HttpRequest.BodyPublishers.ofString(
                                            mapper.writeValueAsString(payload)))
                            .build();
            stage = "TRANSPORT";
            var call =
                    client.sendAsync(
                            request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            HttpResponse<String> response;
            try {
                response = call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException | InterruptedException e) {
                call.cancel(true);
                throw e;
            }
            int status = response.statusCode();
            if (status != 200) {
                log.warn("generation_failure stage=PROVIDER http={}", status);
                throw new BusinessException(status == 408 || status == 504 ? TIMEOUT : FAILED);
            }
            stage = "RESPONSE_JSON";
            JsonNode root = mapper.readTree(response.body());
            String stop = root.path("stop_reason").asString("");
            if (!"end_turn".equals(stop)) {
                log.warn(
                        "generation_failure stage=STOP reason={}",
                        Set.of("max_tokens", "refusal", "stop_sequence").contains(stop)
                                ? stop
                                : "other");
                throw new BusinessException(FAILED);
            }
            stage = "RESULT_JSON";
            for (JsonNode block : root.path("content")) {
                if ("text".equals(block.path("type").asString(""))) {
                    Output value = mapper.readValue(block.path("text").asString(""), Output.class);
                    if (value != null) return value.toResult();
                }
            }
            log.warn("generation_failure stage=EMPTY_RESULT");
            throw new BusinessException(FAILED);
        } catch (BusinessException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("generation_failure stage=INTERRUPTED");
            throw new BusinessException(FAILED);
        } catch (TimeoutException e) {
            log.warn("generation_failure stage=TIMEOUT");
            throw new BusinessException(TIMEOUT);
        } catch (ExecutionException e) {
            log.warn(
                    "generation_failure stage=TRANSPORT type={}",
                    e.getCause().getClass().getSimpleName());
            throw new BusinessException(
                    e.getCause() instanceof HttpTimeoutException ? TIMEOUT : FAILED);
        } catch (RuntimeException e) {
            // HTTP·JSON 예외에는 원문과 요청 헤더가 포함될 수 있다.
            log.warn("generation_failure stage={} type={}", stage, e.getClass().getSimpleName());
            throw new BusinessException(FAILED);
        }
    }
}
