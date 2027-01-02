package com.umc.reply.domain.feedback.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record FeedbackImageUploadRequest(
        @Schema(description = "image/jpeg, image/png, image/heic 중 하나", example = "image/png")
                @NotBlank(message = "사진 형식을 보내 주세요.")
                String contentType,
        @Schema(description = "사진 크기(바이트). 10MB까지", example = "125000")
                @NotNull(message = "사진 크기를 보내 주세요.")
                @Positive(message = "사진 크기는 1바이트 이상이어야 합니다.")
                @JsonDeserialize(using = SizeDeserializer.class)
                Long sizeBytes) {

    /** 12.5를 12로 바꾸지 않고 400으로 답한다. */
    static class SizeDeserializer extends ValueDeserializer<Long> {

        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            return parser.hasToken(JsonToken.VALUE_NUMBER_INT)
                    ? parser.getLongValue()
                    : (Long) context.handleUnexpectedToken(Long.class, parser);
        }
    }
}
