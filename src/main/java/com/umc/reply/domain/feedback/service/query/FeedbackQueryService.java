package com.umc.reply.domain.feedback.service.query;

import com.umc.reply.domain.feedback.dto.response.FeedbackDetailResponse;
import com.umc.reply.domain.feedback.dto.response.FeedbackListResponse;
import com.umc.reply.domain.feedback.entity.Feedback;
import com.umc.reply.domain.feedback.exception.FeedbackErrorCode;
import com.umc.reply.domain.feedback.repository.FeedbackImageRepository;
import com.umc.reply.domain.feedback.repository.FeedbackRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.external.storage.StorageClient;
import com.umc.reply.global.pagination.TimeCursor;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

/** 저장소를 부르므로 트랜잭션을 열지 않는다. 첨부한 사진은 접수한 뒤 바뀌지 않아 문의와 나눠 읽어도 된다. */
@Service
@RequiredArgsConstructor
public class FeedbackQueryService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Duration IMAGE_URL_VALIDITY = Duration.ofMinutes(10);

    private final FeedbackRepository feedbackRepository;
    private final FeedbackImageRepository feedbackImageRepository;
    private final StorageClient storageClient;
    private final Clock clock;

    /** 다음 페이지가 있는지 알기 위해 한 건 더 읽는다. */
    public FeedbackListResponse getMyFeedbacks(long memberId, int size, String cursor) {
        int pageSize = Math.min(size, MAX_PAGE_SIZE);
        TimeCursor after = TimeCursor.decode(cursor);
        List<Feedback> found =
                feedbackRepository.findPage(
                        memberId, after.time(), after.id(), Limit.of(pageSize + 1));
        List<Feedback> page = found.stream().limit(pageSize).toList();
        ZoneId zone = clock.getZone();
        return new FeedbackListResponse(
                feedbackRepository.countByMemberId(memberId),
                page.stream()
                        .map(feedback -> FeedbackListResponse.Item.of(feedback, zone))
                        .toList(),
                found.size() > pageSize ? cursorOf(page.getLast()) : null);
    }

    /** 남의 문의도 없는 문의로 답한다. 사진 주소는 부를 때마다 새로 만든다. */
    public FeedbackDetailResponse getMyFeedback(long memberId, long feedbackId) {
        Feedback feedback =
                feedbackRepository
                        .findByIdAndMemberId(feedbackId, memberId)
                        .orElseThrow(() -> new BusinessException(FeedbackErrorCode.NOT_FOUND));
        List<String> images =
                feedbackImageRepository.findByFeedbackIdOrderByPosition(feedbackId).stream()
                        .map(image ->
                                storageClient.presignDownload(
                                        image.getObjectKey(), IMAGE_URL_VALIDITY))
                        .toList();
        return FeedbackDetailResponse.of(feedback, images, clock.getZone());
    }

    private static String cursorOf(Feedback feedback) {
        return new TimeCursor(feedback.getCreatedAt(), feedback.getId()).encode();
    }
}
