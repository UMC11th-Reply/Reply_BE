package com.umc.reply.domain.feedback.service.command;

import com.umc.reply.domain.feedback.dto.request.FeedbackCreateRequest;
import com.umc.reply.domain.feedback.dto.response.FeedbackCreateResponse;
import com.umc.reply.domain.feedback.entity.Feedback;
import com.umc.reply.domain.feedback.entity.FeedbackImage;
import com.umc.reply.domain.feedback.exception.FeedbackErrorCode;
import com.umc.reply.domain.feedback.repository.FeedbackImageRepository;
import com.umc.reply.domain.feedback.repository.FeedbackRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 문의와 사진 키를 한 트랜잭션으로 저장한다. */
@Service
@RequiredArgsConstructor
@Transactional
class FeedbackSaveService {

    private final FeedbackRepository feedbackRepository;
    private final FeedbackImageRepository feedbackImageRepository;
    private final Clock clock;

    /** 이미 접수한 요청을 찾는다. 같은 키로 다른 내용을 보냈으면 거절한다. */
    @Transactional(readOnly = true)
    public Optional<FeedbackCreateResponse> findSaved(
            long memberId, UUID requestKey, FeedbackCreateRequest request) {
        return feedbackRepository
                .findByMemberIdAndRequestKey(memberId, requestKey)
                .map(feedback -> {
                    if (!isSame(feedback, request)) {
                        throw new BusinessException(CommonErrorCode.DUPLICATE_REQUEST);
                    }
                    return FeedbackCreateResponse.of(feedback, clock.getZone());
                });
    }

    public FeedbackCreateResponse save(
            long memberId, UUID requestKey, FeedbackCreateRequest request) {
        int inserted =
                feedbackRepository.insertIfAbsent(
                        memberId,
                        requestKey,
                        request.type().name(),
                        request.title(),
                        request.content(),
                        nameOf(request.reproduction()),
                        nameOf(request.reason()),
                        request.appVersion(),
                        request.device(),
                        clock.instant().truncatedTo(ChronoUnit.MICROS));
        if (inserted == 1) {
            saveImages(memberId, requestKey, request.imageKeys());
        }
        // 저장도 못 했고 저장된 문의도 없으면 탈퇴한 회원의 토큰이다.
        return findSaved(memberId, requestKey, request)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }

    private void saveImages(long memberId, UUID requestKey, List<String> imageKeys) {
        if (imageKeys.isEmpty()) {
            return;
        }
        long feedbackId =
                feedbackRepository
                        .findByMemberIdAndRequestKey(memberId, requestKey)
                        .orElseThrow()
                        .getId();
        // 같은 사진들을 다른 순서로 보낸 요청과 서로 기다리지 않게 키 순서로 저장한다.
        for (String imageKey : imageKeys.stream().sorted().toList()) {
            int position = imageKeys.indexOf(imageKey) + 1;
            if (feedbackImageRepository.insertIfAbsent(feedbackId, position, imageKey) == 0) {
                throw new BusinessException(FeedbackErrorCode.IMAGE_INVALID);
            }
        }
    }

    private boolean isSame(Feedback feedback, FeedbackCreateRequest request) {
        return feedback.getType() == request.type()
                && Objects.equals(feedback.getTitle(), request.title())
                && Objects.equals(feedback.getContent(), request.content())
                && feedback.getReproduction() == request.reproduction()
                && feedback.getReason() == request.reason()
                && Objects.equals(feedback.getAppVersion(), request.appVersion())
                && Objects.equals(feedback.getDevice(), request.device())
                && imageKeysOf(feedback).equals(request.imageKeys());
    }

    private List<String> imageKeysOf(Feedback feedback) {
        return feedbackImageRepository.findByFeedbackIdOrderByPosition(feedback.getId()).stream()
                .map(FeedbackImage::getObjectKey)
                .toList();
    }

    private static String nameOf(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
