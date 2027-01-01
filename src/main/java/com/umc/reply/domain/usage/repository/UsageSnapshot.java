package com.umc.reply.domain.usage.repository;

import java.time.LocalDate;

/** 같은 시점의 월별 사용량과 하루 집계. 사용 내역이 없는 달은 날짜가 null인 한 행을 반환한다. */
public interface UsageSnapshot {

    String getYearMonth();

    int getBaseCount();

    int getAdCount();

    int getUsedCount();

    LocalDate getDate();

    int getCount();
}
