package com.umc.reply.domain.usage.entity;

import com.umc.reply.domain.usage.enums.UsageStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 생성 요청 하나의 차감 1회. 같은 리뷰라 차감하지 않은 생성은 줄이 없다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UsageHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long monthlyUsageId;

    private Long generationId;

    @Enumerated(EnumType.STRING)
    private UsageStatus status;

    /** 횟수를 잡은 시각 */
    private Instant createdAt;
}
