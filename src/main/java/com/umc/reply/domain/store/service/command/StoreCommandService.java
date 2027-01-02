package com.umc.reply.domain.store.service.command;

import com.umc.reply.domain.store.dto.request.StoreUpdateRequest;
import com.umc.reply.domain.store.dto.response.StoreResponse;
import com.umc.reply.domain.store.entity.Store;
import com.umc.reply.domain.store.enums.ReviewApp;
import com.umc.reply.domain.store.enums.StoreCategory;
import com.umc.reply.domain.store.exception.StoreErrorCode;
import com.umc.reply.domain.store.repository.StoreRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.exception.InvalidInputException;
import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class StoreCommandService {

    private static final int MAX_MENUS = 50;
    private static final int MAX_BANNED_WORDS = 50;

    private final StoreRepository storeRepository;
    private final Clock clock;

    /** 보낸 값만 바꾼다. 목록은 보낸 것으로 통째로 바꾼다. */
    public StoreResponse updateMyStore(long memberId, StoreUpdateRequest request) {
        Store store =
                storeRepository
                        .findWithLockByMemberId(memberId)
                        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));

        if (request.name() != null || request.category() != null || request.reviewApps() != null) {
            changeProfile(store, request);
        }
        if (request.menus() != null) {
            validateList(
                    request.menus(),
                    MAX_MENUS,
                    StoreErrorCode.MENU_LIMIT_EXCEEDED,
                    StoreErrorCode.MENU_DUPLICATED);
            store.changeMenus(request.menus());
        }
        if (request.bannedWords() != null) {
            validateList(
                    request.bannedWords(),
                    MAX_BANNED_WORDS,
                    StoreErrorCode.BANNED_WORD_LIMIT_EXCEEDED,
                    StoreErrorCode.BANNED_WORD_DUPLICATED);
            store.changeBannedWords(request.bannedWords());
        }
        if (request.contact() != null) {
            store.changeContact(request.contact());
        }
        if (request.rewardPolicy() != null) {
            store.changeRewardPolicy(request.rewardPolicy());
        }
        if (request.noticeEnabled() != null) {
            store.changeNoticeEnabled(request.noticeEnabled());
        }
        store.markUpdated(clock.instant());
        return StoreResponse.from(store);
    }

    /** 이름, 업종, 앱은 서로 맞아야 하므로 저장된 값과 합쳐서 확인한다. */
    private void changeProfile(Store store, StoreUpdateRequest request) {
        String name = request.name() != null ? request.name() : store.getName();
        StoreCategory category =
                request.category() != null ? request.category() : store.getCategory();
        Collection<ReviewApp> apps =
                request.reviewApps() != null ? request.reviewApps() : store.getReviewApps();

        if (name == null && category != null) {
            throw new InvalidInputException("name", "가게 이름도 함께 입력해 주세요.");
        }
        if (name != null && category == null) {
            throw new InvalidInputException("category", "업종도 함께 골라 주세요.");
        }
        if (!apps.stream().allMatch(app -> category != null && category.supports(app))) {
            throw new InvalidInputException("reviewApps", "업종에 맞는 앱만 고를 수 있습니다.");
        }
        store.changeProfile(name, category, apps);
    }

    private void validateList(
            List<String> values, int max, StoreErrorCode limitExceeded, StoreErrorCode duplicated) {
        if (values.size() > max) {
            throw new BusinessException(limitExceeded);
        }
        if (new HashSet<>(values).size() < values.size()) {
            throw new BusinessException(duplicated);
        }
    }
}
