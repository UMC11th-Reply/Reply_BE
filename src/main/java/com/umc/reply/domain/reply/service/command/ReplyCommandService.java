package com.umc.reply.domain.reply.service.command;

import com.umc.reply.domain.generation.service.query.GenerationOwnerQueryService;
import com.umc.reply.domain.reply.dto.request.ReplySaveRequest;
import com.umc.reply.domain.reply.dto.response.ReplySaveResponse;
import com.umc.reply.domain.reply.entity.Reply;
import com.umc.reply.domain.reply.repository.ReplyRepository;
import com.umc.reply.domain.store.service.query.StoreIdQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ReplyCommandService {

    private final StoreIdQueryService storeIdQueryService;
    private final GenerationOwnerQueryService generationOwnerQueryService;
    private final ReplyRepository replyRepository;
    private final Clock clock;

    /** 같은 키로 여러 번 불러도 한 번만 저장하고 처음 저장한 답글을 돌려준다. */
    public ReplySaveResponse save(long memberId, UUID requestKey, ReplySaveRequest request) {
        long storeId = storeIdQueryService.getMyStoreId(memberId);
        String review = ReviewSanitizer.sanitize(request.review());

        // 저장한 뒤 생성 기록이 지워지거나 상태가 바뀌어도 재시도에는 처음 결과를 돌려주도록 먼저 찾는다.
        Reply reply =
                replyRepository
                        .findByStoreIdAndRequestKey(storeId, requestKey)
                        .orElseGet(() -> insert(memberId, storeId, requestKey, request, review));
        if (!isSame(reply, request, review)) {
            throw new BusinessException(CommonErrorCode.DUPLICATE_REQUEST);
        }
        return ReplySaveResponse.of(reply, clock.getZone());
    }

    /** 동시에 온 같은 키의 요청이 먼저 저장했으면 그 답글을 돌려준다. */
    private Reply insert(
            long memberId, long storeId, UUID requestKey, ReplySaveRequest request, String review) {
        generationOwnerQueryService.validateSucceeded(memberId, request.generationId());
        int inserted =
                replyRepository.insertIfAbsent(
                        storeId,
                        request.generationId(),
                        requestKey,
                        review,
                        request.content(),
                        request.rating(),
                        request.situation() == null ? null : request.situation().name(),
                        request.urgent(),
                        clock.instant());
        Reply reply = replyRepository.findByStoreIdAndRequestKey(storeId, requestKey).orElseThrow();
        if (inserted == 1) {
            reply.addCauses(request.causes());
        }
        return reply;
    }

    /** 저장할 때와 같은 방법으로 개인정보를 지운 리뷰로 비교한다. 생성 기록이 지워졌으면 그 번호는 비교하지 않는다. */
    private boolean isSame(Reply reply, ReplySaveRequest request, String review) {
        return (reply.getGenerationId() == null
                        || reply.getGenerationId().equals(request.generationId()))
                && Objects.equals(reply.getReview(), review)
                && reply.getContent().equals(request.content())
                && Objects.equals(reply.getRating(), request.rating())
                && reply.getSituation() == request.situation()
                && reply.getCauses().equals(Set.copyOf(request.causes()))
                && reply.isUrgent() == request.urgent();
    }
}
