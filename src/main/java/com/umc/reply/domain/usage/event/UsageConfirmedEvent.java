package com.umc.reply.domain.usage.event;

/** 이번 달 1회를 확정했다. remainingCount는 생성 중이라 잡아 둔 횟수를 빼지 않은 값이라 확정할 때마다 1씩 준다. */
public record UsageConfirmedEvent(long memberId, long generationId, int remainingCount) {}
