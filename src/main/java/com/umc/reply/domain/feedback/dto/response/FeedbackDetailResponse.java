package com.umc.reply.domain.feedback.dto.response;

import com.umc.reply.domain.feedback.entity.Feedback;
import com.umc.reply.domain.feedback.enums.FeedbackReason;
import com.umc.reply.domain.feedback.enums.FeedbackReproduction;
import com.umc.reply.domain.feedback.enums.FeedbackStatus;
import com.umc.reply.domain.feedback.enums.FeedbackType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

public record FeedbackDetailResponse(
        @Schema(description = "문의 번호", example = "41") long id,
        FeedbackType type,
        FeedbackStatus status,
        @Schema(description = "제목. AWKWARD는 없을 수 있음", example = "설정 화면 오류", nullable = true)
                String title,
        @Schema(description = "내용. AWKWARD는 없을 수 있음", example = "두 번 열립니다.", nullable = true)
                String content,
        @Schema(description = "재현 여부. BUG만 있음", nullable = true) FeedbackReproduction reproduction,
        @Schema(description = "어색한 이유. AWKWARD만 있음", nullable = true) FeedbackReason reason,
        @Schema(description = "앱 버전", example = "1.0.0", nullable = true) String appVersion,
        @Schema(description = "기기와 OS", example = "iPhone 16e · iOS 18.6", nullable = true)
                String device,
        @Schema(description = "첨부한 순서대로 사진 조회 주소. 10분 뒤 만료") List<String> images,
        @Schema(description = "접수 시각", example = "2026-12-28T14:06:00+09:00")
                OffsetDateTime createdAt,
        @Schema(description = "Reply 팀의 답변. 답변 전이면 null", nullable = true) Answer answer) {

    @Schema(name = "FeedbackAnswer")
    public record Answer(
            @Schema(description = "답변 내용", example = "다음 업데이트에서 고칠게요.") String content,
            @Schema(description = "답변 시각", example = "2026-12-29T10:00:00+09:00")
                    OffsetDateTime answeredAt) {}

    public static FeedbackDetailResponse of(Feedback feedback, List<String> images, ZoneId zone) {
        return new FeedbackDetailResponse(
                feedback.getId(),
                feedback.getType(),
                feedback.getStatus(),
                feedback.getTitle(),
                feedback.getContent(),
                feedback.getReproduction(),
                feedback.getReason(),
                feedback.getAppVersion(),
                feedback.getDevice(),
                images,
                feedback.getCreatedAt().atZone(zone).toOffsetDateTime(),
                feedback.getAnswer() == null
                        ? null
                        : new Answer(
                                feedback.getAnswer(),
                                feedback.getAnsweredAt().atZone(zone).toOffsetDateTime()));
    }
}
