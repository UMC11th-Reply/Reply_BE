package com.umc.reply.domain.reply.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

/** 리뷰의 상황. 칭찬, 부분 불만, 심각한 불만, 요구, 악성 순서다. */
public enum ReviewSituation {
    PRAISE,
    COMPLAINT,
    SEVERE,
    REQUEST,
    MALICIOUS;

    /** 숫자를 순서로 읽어 다른 코드로 바꾸지 않도록 이름으로만 찾는다. */
    @JsonCreator
    static ReviewSituation from(String name) {
        return valueOf(name);
    }
}
