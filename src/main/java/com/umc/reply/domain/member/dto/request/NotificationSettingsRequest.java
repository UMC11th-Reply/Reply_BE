package com.umc.reply.domain.member.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

/** 바꿀 값만 받는다. 보내지 않은 값은 null이다. */
public record NotificationSettingsRequest(
        @Schema(description = "전체 알림. 끄면 푸시만 보내지 않음", example = "true")
                @JsonDeserialize(using = StrictBoolean.class)
                Boolean allAlert,
        @Schema(description = "크레딧 알림", example = "true")
                @JsonDeserialize(using = StrictBoolean.class)
                Boolean creditAlert,
        @Schema(description = "서비스 공지 알림", example = "true")
                @JsonDeserialize(using = StrictBoolean.class)
                Boolean serviceAlert,
        @Schema(description = "월간 리포트 알림", example = "true")
                @JsonDeserialize(using = StrictBoolean.class)
                Boolean reportAlert) {

    /** null, 숫자, 문자열을 true나 false로 바꾸지 않고 400으로 답한다. */
    static class StrictBoolean extends ValueDeserializer<Boolean> {

        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context) {
            return parser.hasToken(JsonToken.VALUE_TRUE) || parser.hasToken(JsonToken.VALUE_FALSE)
                    ? parser.getBooleanValue()
                    : (Boolean) context.handleUnexpectedToken(Boolean.class, parser);
        }

        @Override
        public Boolean getNullValue(DeserializationContext context) {
            return context.reportInputMismatch(this, "null은 보낼 수 없습니다.");
        }

        @Override
        public Object getAbsentValue(DeserializationContext context) {
            return null;
        }
    }
}
