package com.umc.reply.domain.feedback.entity;

import com.umc.reply.domain.feedback.enums.FeedbackReason;
import com.umc.reply.domain.feedback.enums.FeedbackReproduction;
import com.umc.reply.domain.feedback.enums.FeedbackStatus;
import com.umc.reply.domain.feedback.enums.FeedbackType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 고객센터 문의. 답변과 상태는 관리자 화면에서 바꾼다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Feedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long memberId;

    /** 앱이 보낸 Idempotency-Key. 회원마다 한 번만 저장한다. */
    private UUID requestKey;

    @Enumerated(EnumType.STRING)
    private FeedbackType type;

    private String title;

    private String content;

    @Enumerated(EnumType.STRING)
    private FeedbackReproduction reproduction;

    @Enumerated(EnumType.STRING)
    private FeedbackReason reason;

    private String appVersion;

    private String device;

    @Enumerated(EnumType.STRING)
    private FeedbackStatus status;

    private String answer;

    private Instant answeredAt;

    private Instant createdAt;

    public void answer(String answer, Instant answeredAt) {
        this.answer = answer;
        this.answeredAt = answeredAt;
        this.status = FeedbackStatus.ANSWERED;
    }
}
