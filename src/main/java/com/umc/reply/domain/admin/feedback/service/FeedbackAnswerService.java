package com.umc.reply.domain.admin.feedback.service;

import com.umc.reply.domain.feedback.entity.Feedback;
import com.umc.reply.domain.feedback.enums.FeedbackStatus;
import com.umc.reply.domain.feedback.exception.FeedbackErrorCode;
import com.umc.reply.domain.feedback.repository.FeedbackRepository;
import com.umc.reply.domain.notification.entity.NotificationTarget;
import com.umc.reply.domain.notification.enums.NotificationType;
import com.umc.reply.domain.notification.service.command.NotificationCommandService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FeedbackAnswerService {

    private final FeedbackRepository feedbacks;
    private final NotificationCommandService notifications;
    private final Clock clock;

    @Transactional
    public void answer(long id, String answer) {
        Feedback feedback =
                feedbacks
                        .findWithLockById(id)
                        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
        if (feedback.getStatus() != FeedbackStatus.RECEIVED || feedback.getAnswer() != null) {
            throw new BusinessException(FeedbackErrorCode.ALREADY_ANSWERED);
        }
        feedback.answer(answer, clock.instant().truncatedTo(ChronoUnit.MICROS));
        notifications.createNotification(
                feedback.getMemberId(),
                NotificationType.FEEDBACK_ANSWER,
                "FEEDBACK_ANSWER:" + id,
                "문의 답변이 도착했어요",
                feedback.getTitle(),
                NotificationTarget.feedback(id));
    }
}
