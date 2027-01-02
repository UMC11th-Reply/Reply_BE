package com.umc.reply.global.validation;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** 파일 크기로 보낸 12.5를 12로 바꾸지 않고 400으로 답한다. */
public class FileSizeDeserializer extends ValueDeserializer<Long> {

    @Override
    public Long deserialize(JsonParser parser, DeserializationContext context) {
        return parser.hasToken(JsonToken.VALUE_NUMBER_INT)
                ? parser.getLongValue()
                : (Long) context.handleUnexpectedToken(Long.class, parser);
    }
}
