package com.umc.reply.domain.feedback.enums;

/** 문의 유형. */
public enum FeedbackType {
    /** 문의하기 */
    INQUIRY,
    /** 버그 신고. 재현 여부가 필수이고 사진을 첨부할 수 있다. */
    BUG,
    /** 기능 제안 */
    SUGGESTION,
    /** 답글이 어색해요. 사유만으로 보낼 수 있다. */
    AWKWARD,
    /** 칭찬하기 */
    PRAISE
}
