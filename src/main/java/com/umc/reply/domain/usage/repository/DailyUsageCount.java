package com.umc.reply.domain.usage.repository;

import java.time.LocalDate;

/** 날짜별 사용 횟수 조회 결과. */
public interface DailyUsageCount {

    LocalDate getDate();

    int getCount();
}
