package com.umc.reply.domain.reply.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 답글 목록에서 고르는 필터. 앱의 불만 필터는 COMPLAINT, SEVERE, MALICIOUS를 함께 보낸다. */
@Getter
@RequiredArgsConstructor
public enum ReplyFilter {
    PRAISE(ReviewSituation.PRAISE),
    COMPLAINT(ReviewSituation.COMPLAINT),
    SEVERE(ReviewSituation.SEVERE),
    REQUEST(ReviewSituation.REQUEST),
    MALICIOUS(ReviewSituation.MALICIOUS),
    /** 상황과 관계없이 긴급으로 저장한 답글 */
    URGENT(null);

    private final ReviewSituation situation;
}
