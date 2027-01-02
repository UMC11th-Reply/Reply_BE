package com.umc.reply.domain.generation.dto.request;

import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.port.ReplyModel.Cause;
import com.umc.reply.domain.generation.port.ReplyModel.Situation;
import jakarta.validation.constraints.*;
import java.util.List;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public final class GenerationRequests {
    private GenerationRequests() {}

    public record Create(
            @NotBlank String review,
            @Min(1) @Max(5) @JsonDeserialize(using = StarRating.class) Integer rating,
            @NotNull Tone tone) {}

    public record Regenerate(
            @NotBlank String review,
            @Min(1) @Max(5) @JsonDeserialize(using = StarRating.class) Integer rating,
            @NotNull Tone tone,
            Situation situation,
            @Size(max = 2) List<@NotNull Cause> causes) {}

    public record Polish(
            @NotBlank String text,
            String review,
            @Positive @JsonDeserialize(using = GenerationId.class) Long generationId) {}

    // 소수점 이하를 버리면 다른 생성 건에 연결될 수 있다.
    static final class GenerationId extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT))
                return context.reportInputMismatch(Long.class, "생성 ID는 양의 정수여야 합니다.");
            return parser.getLongValue();
        }
    }

    // 숫자 3.5가 정수 3으로 자동 변환되지 않도록 두 요청의 별점에만 적용한다.
    static final class StarRating extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT))
                return context.reportInputMismatch(Integer.class, "별점은 1~5 사이의 정수여야 합니다.");
            return parser.getIntValue();
        }
    }
}
