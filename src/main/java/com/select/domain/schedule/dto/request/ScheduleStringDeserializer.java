package com.select.domain.schedule.dto.request;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

// 일정의 제목·메모 등이 숫자나 불리언에서 문자열로 자동 변환되지 않도록 한다.
public class ScheduleStringDeserializer extends ValueDeserializer<String> {
    @Override
    public String deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.hasToken(JsonToken.VALUE_STRING)) {
            return context.reportInputMismatch(String.class, "문자열을 입력해 주세요.");
        }
        return parser.getString();
    }
}
