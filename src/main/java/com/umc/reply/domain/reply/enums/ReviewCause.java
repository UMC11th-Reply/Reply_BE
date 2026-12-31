package com.umc.reply.domain.reply.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

/** 불만의 원인. 맛, 양, 포장, 배달, 대기 지연, 누락, 위생, 가격, 응대 순서다. */
public enum ReviewCause {
    TASTE,
    QUANTITY,
    PACKAGING,
    DELIVERY,
    DELAY,
    MISSING,
    HYGIENE,
    PRICE,
    SERVICE;

    /** 숫자를 순서로 읽어 다른 코드로 바꾸지 않도록 이름으로만 찾는다. */
    @JsonCreator
    static ReviewCause from(String name) {
        return valueOf(name);
    }
}
