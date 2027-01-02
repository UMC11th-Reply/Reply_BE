package com.umc.reply.domain.store.service.query;

import com.umc.reply.domain.store.dto.response.NoticeListResponse;
import com.umc.reply.domain.store.dto.response.NoticeResponse;
import com.umc.reply.domain.store.entity.Store;
import com.umc.reply.domain.store.entity.StoreNotice;
import com.umc.reply.domain.store.repository.StoreNoticeRepository;
import com.umc.reply.domain.store.repository.StoreRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 가게와 공지를 나눠 읽는 사이에 저장돼도 같은 시점의 값을 돌려준다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class NoticeQueryService {

    private final StoreRepository storeRepository;
    private final StoreNoticeRepository storeNoticeRepository;
    private final Clock clock;

    public NoticeListResponse getMyNotices(long memberId) {
        Store store =
                storeRepository
                        .findByMemberId(memberId)
                        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
        LocalDate today = LocalDate.now(clock);
        List<StoreNotice> notices =
                storeNoticeRepository.findByStoreIdOrderBySortOrderAscIdAsc(store.getId());
        return new NoticeListResponse(
                store.isNoticeEnabled(),
                toKoreanTime(store.getNoticeUpdatedAt()),
                sort(notices, today).map(notice -> NoticeResponse.of(notice, today)).toList());
    }

    /** 고정, 진행 중·예정, 최근에 끝난 순서. 고정과 진행 중·예정 안에서는 직접 정한 순서를 따른다. */
    private Stream<StoreNotice> sort(List<StoreNotice> notices, LocalDate today) {
        Stream<StoreNotice> pinned = notices.stream().filter(StoreNotice::isPinned);
        Stream<StoreNotice> active =
                notices.stream().filter(notice -> !notice.isPinned() && !notice.isEndedOn(today));
        Stream<StoreNotice> ended =
                notices.stream()
                        .filter(notice -> notice.isEndedOn(today))
                        .sorted(Comparator.comparing(StoreNotice::getEndDate).reversed());
        return Stream.of(pinned, active, ended).flatMap(stream -> stream);
    }

    private OffsetDateTime toKoreanTime(Instant instant) {
        return instant == null ? null : instant.atZone(clock.getZone()).toOffsetDateTime();
    }
}
