package com.umc.reply.domain.usage.enums;

/** 차감 상태. */
public enum UsageStatus {
    /** 생성 중이라 잡아 둠 */
    RESERVED,
    /** 생성에 성공해 차감함 */
    CONFIRMED,
    /** 실패해서 돌려줌 */
    CANCELED
}
