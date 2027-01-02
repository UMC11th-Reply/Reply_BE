package com.umc.reply.domain.usage.service.command;

import com.umc.reply.domain.usage.exception.UsageErrorCode;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.external.ad.AdMobReward;
import com.umc.reply.global.external.ad.AdMobVerifier;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 공개 키를 외부에서 받을 수 있어 트랜잭션을 열지 않고, 횟수를 더할 때만 연다. */
@Slf4j
@Service
public class AdRewardCommandService {

    private final AdMobVerifier adMobVerifier;
    private final UsageCommandService usageCommandService;
    private final Set<String> adUnitIds;

    public AdRewardCommandService(
            AdMobVerifier adMobVerifier,
            UsageCommandService usageCommandService,
            @Value("${reply.admob.ad-unit-ids}") Set<String> adUnitIds) {
        this.adMobVerifier = adMobVerifier;
        this.usageCommandService = usageCommandService;
        this.adUnitIds = adUnitIds;
    }

    /** 200이 아니면 광고사가 다시 보내므로, 다시 받아도 결과가 같은 요청은 보상만 주지 않고 끝낸다. */
    public void receive(String rawQuery) {
        AdMobReward reward =
                adMobVerifier
                        .verify(rawQuery)
                        .orElseThrow(() -> {
                            log.warn("광고 보상 콜백의 서명이 올바르지 않습니다.");
                            return new BusinessException(UsageErrorCode.AD_SIGNATURE_INVALID);
                        });
        // 서명은 모든 AdMob 앱이 같은 키를 쓴다. 우리 광고가 아니면 다른 사람이 만든 보상이다.
        if (!adUnitIds.contains(reward.adUnit())) {
            log.warn("우리 광고가 아닌 보상 콜백입니다.");
            return;
        }
        if (reward.userId() == null || !reward.userId().matches("[1-9][0-9]{0,17}")) {
            log.warn("광고 보상 콜백에 회원 번호가 없습니다.");
            return;
        }
        usageCommandService.rewardAd(Long.parseLong(reward.userId()), reward.transactionId());
    }
}
