package com.umc.reply.global.external.ad;

/** 서명을 확인한 광고 보상. userId는 앱이 광고를 띄울 때 넣은 값이고 없으면 null이다. */
public record AdMobReward(String adUnit, String transactionId, String userId) {}
