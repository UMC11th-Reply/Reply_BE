package com.umc.reply.domain.store.enums;

import static com.umc.reply.domain.store.enums.ReviewApp.BAEMIN;
import static com.umc.reply.domain.store.enums.ReviewApp.COUPANG_EATS;
import static com.umc.reply.domain.store.enums.ReviewApp.DDANGYO;
import static com.umc.reply.domain.store.enums.ReviewApp.GOOGLE_MAPS;
import static com.umc.reply.domain.store.enums.ReviewApp.KAKAO_MAP;
import static com.umc.reply.domain.store.enums.ReviewApp.NAVER_PLACE;
import static com.umc.reply.domain.store.enums.ReviewApp.SMART_STORE;
import static com.umc.reply.domain.store.enums.ReviewApp.YANOLJA;
import static com.umc.reply.domain.store.enums.ReviewApp.YEOGI;
import static com.umc.reply.domain.store.enums.ReviewApp.YOGIYO;

import java.util.Set;

/** 업종. 괄호 안은 이 업종에서만 더 고를 수 있는 앱이다. */
public enum StoreCategory {
    RESTAURANT(BAEMIN, COUPANG_EATS, YOGIYO, DDANGYO),
    CAFE(BAEMIN, COUPANG_EATS, YOGIYO, DDANGYO),
    PUB(BAEMIN, COUPANG_EATS, YOGIYO, DDANGYO),
    HAIR,
    BEAUTY,
    FITNESS,
    LODGING(YANOLJA, YEOGI),
    EDUCATION,
    PET,
    SHOPPING(SMART_STORE),
    LIVING,
    ETC;

    private static final Set<ReviewApp> COMMON_APPS =
            Set.of(NAVER_PLACE, KAKAO_MAP, GOOGLE_MAPS, ReviewApp.ETC);

    private final Set<ReviewApp> ownApps;

    StoreCategory(ReviewApp... ownApps) {
        this.ownApps = Set.of(ownApps);
    }

    /** 업종이 기타면 모든 앱을 고를 수 있다. */
    public boolean supports(ReviewApp app) {
        return this == ETC || COMMON_APPS.contains(app) || ownApps.contains(app);
    }
}
