package com.umc.reply.domain.admin.feedback.service;

import com.umc.reply.domain.admin.feedback.dto.AdminFeedbackDetailResponse;
import com.umc.reply.domain.admin.feedback.dto.AdminFeedbackPageResponse;
import com.umc.reply.domain.admin.feedback.dto.AdminFeedbackSummaryResponse;
import com.umc.reply.domain.admin.feedback.enums.FeedbackSort;
import com.umc.reply.domain.feedback.entity.Feedback;
import com.umc.reply.domain.feedback.entity.FeedbackImage;
import com.umc.reply.domain.feedback.repository.FeedbackImageRepository;
import com.umc.reply.domain.feedback.repository.FeedbackRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminFeedbackQueryService {

    private static final int PAGE_SIZE = 20;

    private final FeedbackRepository feedbacks;
    private final FeedbackImageRepository images;

    public AdminFeedbackPageResponse listForAdmin(int page, FeedbackSort sort) {
        var slice = feedbacks.findAllBy(PageRequest.of(page, PAGE_SIZE, sort.getSort()));
        return new AdminFeedbackPageResponse(
                slice.map(AdminFeedbackSummaryResponse::from).getContent(), slice.hasNext());
    }

    public AdminFeedbackDetailResponse getForAdmin(long id) {
        Feedback feedback = feedbacks.findById(id).orElseThrow(AdminFeedbackQueryService::notFound);
        List<Short> positions =
                images.findByFeedbackIdOrderByPosition(id).stream()
                        .map(FeedbackImage::getPosition)
                        .toList();
        return new AdminFeedbackDetailResponse(
                AdminFeedbackSummaryResponse.from(feedback),
                feedback.getContent(),
                feedback.getReproduction() == null ? null : feedback.getReproduction().name(),
                feedback.getReason() == null ? null : feedback.getReason().name(),
                feedback.getAppVersion(),
                feedback.getDevice(),
                feedback.getAnswer(),
                feedback.getAnsweredAt(),
                positions);
    }

    public String findAdminImageKey(long id, short position) {
        return images.findByFeedbackIdAndPosition(id, position)
                .orElseThrow(AdminFeedbackQueryService::notFound)
                .getObjectKey();
    }

    private static BusinessException notFound() {
        return new BusinessException(CommonErrorCode.NOT_FOUND);
    }
}
