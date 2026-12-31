package com.umc.reply.domain.reply.service.query;

import com.umc.reply.domain.reply.dto.request.ReplySearchRequest;
import com.umc.reply.domain.reply.dto.response.ReplyListResponse;
import com.umc.reply.domain.reply.dto.response.ReplyListResponse.CauseCount;
import com.umc.reply.domain.reply.dto.response.ReplyResponse;
import com.umc.reply.domain.reply.entity.Reply;
import com.umc.reply.domain.reply.enums.ReviewSituation;
import com.umc.reply.domain.reply.exception.ReplyErrorCode;
import com.umc.reply.domain.reply.repository.ReplyRepository;
import com.umc.reply.domain.reply.repository.ReplySpecification;
import com.umc.reply.domain.reply.service.ReplyPeriod;
import com.umc.reply.domain.store.service.query.StoreIdQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.InvalidInputException;
import com.umc.reply.global.pagination.TimeCursor;
import java.text.Normalizer;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReplyQueryService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    /** 앱의 불만 필터에 들어가는 상황. */
    private static final Set<ReviewSituation> COMPLAINTS =
            Set.of(ReviewSituation.COMPLAINT, ReviewSituation.SEVERE, ReviewSituation.MALICIOUS);

    private final StoreIdQueryService storeIdQueryService;
    private final ReplyRepository replyRepository;
    private final Clock clock;

    /** 건수와 목록이 같은 순간의 답글을 보게 한다. 다음 페이지가 있는지 알기 위해 한 건 더 읽는다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReplyListResponse getMyReplies(long memberId, ReplySearchRequest request) {
        ReplyPeriod period = periodOf(request);
        String keyword = patternOf(request.keyword());
        TimeCursor cursor = TimeCursor.decode(request.cursor());
        int pageSize = Math.min(request.size(), MAX_PAGE_SIZE);
        long storeId = storeIdQueryService.getMyStoreId(memberId);

        Specification<Reply> condition =
                ReplySpecification.searched(storeId, period.from(), period.to(), keyword)
                        .and(ReplySpecification.matchesAny(request.filters()))
                        .and(ReplySpecification.hasCause(request.cause()));
        List<Reply> found =
                replyRepository.findBy(
                        condition.and(ReplySpecification.after(cursor)),
                        query -> query.sortBy(NEWEST_FIRST).limit(pageSize + 1).all());
        List<Reply> page = found.stream().limit(pageSize).toList();
        ZoneId zone = clock.getZone();
        return new ReplyListResponse(
                replyRepository.count(condition),
                page.stream().map(reply -> ReplyResponse.of(reply, zone)).toList(),
                found.size() > pageSize ? cursorOf(page.getLast()) : null,
                countCauses(storeId, period, keyword));
    }

    /** 다른 가게의 답글도 없는 답글로 답한다. */
    public ReplyResponse getMyReply(long memberId, long replyId) {
        long storeId = storeIdQueryService.getMyStoreId(memberId);
        return replyRepository
                .findByIdAndStoreId(replyId, storeId)
                .map(reply -> ReplyResponse.of(reply, clock.getZone()))
                .orElseThrow(() -> new BusinessException(ReplyErrorCode.NOT_FOUND));
    }

    private ReplyPeriod periodOf(ReplySearchRequest request) {
        if (request.yearMonth() == null) {
            return ReplyPeriod.ofDates(request.startDate(), request.endDate(), clock);
        }
        if (request.startDate() != null || request.endDate() != null) {
            throw new InvalidInputException("yearMonth", "월과 기간은 함께 보낼 수 없습니다.");
        }
        return ReplyPeriod.ofMonth(request.yearMonth(), clock.getZone());
    }

    /** 검색어에 든 %와 _도 글자 그대로 찾는다. 검색어가 없으면 모든 글에 맞는다. */
    private static String patternOf(String keyword) {
        if (keyword == null) {
            return "%";
        }
        // 리뷰는 자모를 합쳐 저장하므로 자모가 나뉜 검색어도 합친다.
        String word =
                Normalizer.normalize(keyword, Normalizer.Form.NFC).strip().toLowerCase(Locale.ROOT);
        return "%" + word.replaceAll("[!%_]", "!$0") + "%";
    }

    /** 건수가 많은 원인부터, 같으면 정해진 원인 순서대로 돌려준다. */
    private List<CauseCount> countCauses(long storeId, ReplyPeriod period, String keyword) {
        return replyRepository
                .countCauses(storeId, period.from(), period.to(), keyword, COMPLAINTS)
                .stream()
                .map(count -> new CauseCount(count.getCause(), count.getCount()))
                .sorted(
                        Comparator.comparingLong(CauseCount::count)
                                .reversed()
                                .thenComparing(CauseCount::cause))
                .toList();
    }

    private static String cursorOf(Reply reply) {
        return new TimeCursor(reply.getCreatedAt(), reply.getId()).encode();
    }
}
