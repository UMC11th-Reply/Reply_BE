package com.umc.reply.domain.store.dto.response;

import com.umc.reply.domain.store.entity.Store;
import com.umc.reply.domain.store.enums.ReviewApp;
import com.umc.reply.domain.store.enums.StoreCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record StoreResponse(
        @Schema(description = "가게 이름. 건너뛴 회원은 null") String name,
        @Schema(description = "업종. 건너뛴 회원은 null") StoreCategory category,
        List<ReviewApp> reviewApps,
        List<String> menus,
        @Schema(description = "연락처. 없으면 null") String contact,
        @Schema(description = "보상 정책. 없으면 null") String rewardPolicy,
        List<String> bannedWords,
        boolean noticeEnabled) {

    public static StoreResponse from(Store store) {
        return new StoreResponse(
                store.getName(),
                store.getCategory(),
                store.getReviewApps().stream().sorted().toList(),
                List.copyOf(store.getMenus()),
                store.getContact(),
                store.getRewardPolicy(),
                List.copyOf(store.getBannedWords()),
                store.isNoticeEnabled());
    }
}
