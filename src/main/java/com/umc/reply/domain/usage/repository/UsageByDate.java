package com.umc.reply.domain.usage.repository;

import java.time.LocalDate;

/** 한 달 횟수와 그중 하루의 사용 횟수. 쓴 날이 없으면 date가 null이고 count가 0이다. */
public interface UsageByDate {

    int getBaseCount();

    int getAdCount();

    int getUsedCount();

    LocalDate getDate();

    int getCount();
}
