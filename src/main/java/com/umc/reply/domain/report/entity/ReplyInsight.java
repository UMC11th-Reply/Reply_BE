package com.umc.reply.domain.report.entity;

import com.umc.reply.domain.report.enums.InsightType;
import com.umc.reply.domain.report.enums.MenuSentiment;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 답글 하나의 리뷰에서 AI가 찾은 메뉴 반응이나 요청. 답글을 지우면 함께 지워진다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReplyInsight {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long replyId;

    @Enumerated(EnumType.STRING)
    private InsightType type;

    /** 메뉴 이름이나 요청 */
    private String label;

    /** 요청이면 null */
    @Enumerated(EnumType.STRING)
    private MenuSentiment sentiment;

    public static ReplyInsight of(
            long replyId, InsightType type, String label, MenuSentiment sentiment) {
        ReplyInsight insight = new ReplyInsight();
        insight.replyId = replyId;
        insight.type = type;
        insight.label = label;
        insight.sentiment = sentiment;
        return insight;
    }
}
