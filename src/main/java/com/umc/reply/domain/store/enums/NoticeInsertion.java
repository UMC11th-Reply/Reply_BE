package com.umc.reply.domain.store.enums;

/** 공지를 답글에 넣는 방식. */
public enum NoticeInsertion {
    WHEN_RELATED,
    /** 끝난 공지를 빼고 한 공지에만 설정할 수 있다. */
    EVERY_REPLY
}
