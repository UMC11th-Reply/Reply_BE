package com.umc.reply.domain.usage.event;

/** 광고 보상을 저장했다. remainingCount는 화면에 보이는 남은 횟수다. */
public record AdRewardedEvent(long memberId, long adRewardId, int remainingCount) {}
