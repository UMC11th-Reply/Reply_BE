package com.umc.reply.domain.usage.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원 한 명의 한 달 횟수. usedCount에는 생성 중이라 잡아 둔 횟수도 들어간다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MonthlyUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long memberId;

    /** 한국 시간 기준 월. 예: 2026-12 */
    private String yearMonth;

    private int baseCount;

    private int adCount;

    private int usedCount;

    public int getRemainingCount() {
        return baseCount + adCount - usedCount;
    }
}
