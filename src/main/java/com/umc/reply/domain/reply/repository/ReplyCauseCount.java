package com.umc.reply.domain.reply.repository;

import com.umc.reply.domain.reply.enums.ReviewCause;

/** 원인마다 센 답글 수. */
public interface ReplyCauseCount {

    ReviewCause getCause();

    long getCount();
}
