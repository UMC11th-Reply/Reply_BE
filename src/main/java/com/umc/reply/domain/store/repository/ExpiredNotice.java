package com.umc.reply.domain.store.repository;

/** 기간이 끝나 답글에서 빠진 공지와 알림을 받을 회원. */
public interface ExpiredNotice {

    long getNoticeId();

    String getContent();

    long getMemberId();
}
