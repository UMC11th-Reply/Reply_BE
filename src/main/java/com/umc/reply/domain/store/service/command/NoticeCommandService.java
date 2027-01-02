package com.umc.reply.domain.store.service.command;

import com.umc.reply.domain.store.dto.request.NoticeCreateRequest;
import com.umc.reply.domain.store.dto.request.NoticeUpdateRequest;
import com.umc.reply.domain.store.dto.response.NoticeResponse;
import com.umc.reply.domain.store.entity.Store;
import com.umc.reply.domain.store.entity.StoreNotice;
import com.umc.reply.domain.store.enums.NoticeInsertion;
import com.umc.reply.domain.store.exception.NoticeErrorCode;
import com.umc.reply.domain.store.repository.StoreNoticeRepository;
import com.umc.reply.domain.store.repository.StoreRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.exception.InvalidInputException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 개수 제한을 동시에 넘지 않도록 가게를 먼저 잠그고 공지를 센다. */
@Service
@RequiredArgsConstructor
@Transactional
public class NoticeCommandService {

    private static final int MAX_NOTICES = 10;
    private static final int MAX_PINNED = 3;

    private final StoreRepository storeRepository;
    private final StoreNoticeRepository storeNoticeRepository;
    private final Clock clock;

    public NoticeResponse create(long memberId, NoticeCreateRequest request) {
        LocalDate today = LocalDate.now(clock);
        if (!request.pinned()) {
            validatePeriod(request.startDate(), request.endDate(), today, true);
        }
        Store store = lockStore(memberId);
        List<StoreNotice> notices = findNotices(store);
        if (notices.size() >= MAX_NOTICES) {
            throw new BusinessException(NoticeErrorCode.LIMIT_EXCEEDED);
        }
        validateLimits(notices, request.pinned(), request.insertion(), today);

        int lastOrder = notices.isEmpty() ? -1 : notices.getLast().getSortOrder();
        StoreNotice notice = new StoreNotice(store.getId(), lastOrder + 1);
        notice.change(
                request.content(),
                request.insertion(),
                request.pinned(),
                request.startDate(),
                request.endDate());
        storeNoticeRepository.save(notice);
        store.markNoticeUpdated(clock.instant());
        return NoticeResponse.of(notice, today);
    }

    /** 보낸 값만 바꾼다. 끝난 공지를 고칠 때는 새 날짜를 모두 받아 다시 등록한다. */
    public NoticeResponse update(long memberId, long noticeId, NoticeUpdateRequest request) {
        LocalDate today = LocalDate.now(clock);
        Store store = lockStore(memberId);
        List<StoreNotice> notices = findNotices(store);
        StoreNotice notice = findNotice(notices, noticeId);

        String content = request.content() != null ? request.content() : notice.getContent();
        NoticeInsertion insertion =
                request.insertion() != null ? request.insertion() : notice.getInsertion();
        boolean pinned = request.pinned() != null ? request.pinned() : notice.isPinned();
        boolean keepsDates = !notice.isEndedOn(today);
        LocalDate startDate =
                request.startDate() == null && keepsDates
                        ? notice.getStartDate()
                        : request.startDate();
        LocalDate endDate =
                request.endDate() == null && keepsDates ? notice.getEndDate() : request.endDate();

        if (!pinned) {
            // 이미 시작한 공지는 시작하는 날을 바꾸지 않으면 지난 날짜여도 그대로 둔다.
            boolean startChanged = !keepsDates || !Objects.equals(startDate, notice.getStartDate());
            validatePeriod(startDate, endDate, today, startChanged);
        }
        List<StoreNotice> others = notices.stream().filter(other -> other != notice).toList();
        validateLimits(others, pinned, insertion, today);

        notice.change(content, insertion, pinned, startDate, endDate);
        store.markNoticeUpdated(clock.instant());
        return NoticeResponse.of(notice, today);
    }

    public void delete(long memberId, long noticeId) {
        Store store = lockStore(memberId);
        storeNoticeRepository.delete(findNotice(findNotices(store), noticeId));
        store.markNoticeUpdated(clock.instant());
    }

    /** 끝난 공지까지 내 공지 번호를 모두 한 번씩 받는다. */
    public void reorder(long memberId, List<Long> noticeIds) {
        Store store = lockStore(memberId);
        List<StoreNotice> notices = findNotices(store);
        List<Long> savedIds = notices.stream().map(StoreNotice::getId).toList();
        if (noticeIds.size() != savedIds.size()
                || !new HashSet<>(noticeIds).equals(new HashSet<>(savedIds))) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        notices.forEach(notice -> notice.changeSortOrder(noticeIds.indexOf(notice.getId())));
        store.markNoticeUpdated(clock.instant());
    }

    private Store lockStore(long memberId) {
        return storeRepository
                .findWithLockByMemberId(memberId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }

    private List<StoreNotice> findNotices(Store store) {
        return storeNoticeRepository.findByStoreIdOrderBySortOrderAscIdAsc(store.getId());
    }

    /** 남의 공지도 없는 공지로 답한다. */
    private StoreNotice findNotice(List<StoreNotice> myNotices, long noticeId) {
        return myNotices.stream()
                .filter(notice -> notice.getId() == noticeId)
                .findFirst()
                .orElseThrow(() -> new BusinessException(NoticeErrorCode.NOT_FOUND));
    }

    private void validatePeriod(
            LocalDate startDate, LocalDate endDate, LocalDate today, boolean startChanged) {
        if (startDate == null) {
            throw new InvalidInputException("startDate", "시작하는 날을 골라 주세요.");
        }
        if (endDate == null) {
            throw new InvalidInputException("endDate", "끝나는 날을 골라 주세요.");
        }
        if (startChanged && startDate.isBefore(today)) {
            throw new InvalidInputException("startDate", "오늘이나 그 뒤로 골라 주세요.");
        }
        if (endDate.isBefore(today)) {
            throw new InvalidInputException("endDate", "오늘이나 그 뒤로 골라 주세요.");
        }
        if (endDate.isBefore(startDate)) {
            throw new InvalidInputException("endDate", "시작하는 날보다 앞일 수 없습니다.");
        }
    }

    /** '모든 답글에'는 끝난 공지를 빼고 센다. */
    private void validateLimits(
            List<StoreNotice> others, boolean pinned, NoticeInsertion insertion, LocalDate today) {
        if (pinned && others.stream().filter(StoreNotice::isPinned).count() >= MAX_PINNED) {
            throw new BusinessException(NoticeErrorCode.PIN_LIMIT_EXCEEDED);
        }
        if (insertion == NoticeInsertion.EVERY_REPLY
                && others.stream()
                        .anyMatch(other ->
                                other.getInsertion() == NoticeInsertion.EVERY_REPLY
                                        && !other.isEndedOn(today))) {
            throw new BusinessException(NoticeErrorCode.EVERY_REPLY_EXISTS);
        }
    }
}
