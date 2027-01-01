package com.umc.reply.domain.report.port;

import com.umc.reply.domain.report.entity.ReportImprovement;
import com.umc.reply.domain.report.enums.InsightType;
import com.umc.reply.domain.report.enums.MenuSentiment;
import java.util.List;

/**
 * AI가 만든 문구와 분석값. 앱에 보낼 수 없는 값이면 만들 때 예외를 던진다.
 *
 * @param improvement 고쳐볼 점이 없으면 null
 */
public record ReportDraft(String summary, ReportImprovement improvement, List<Insight> insights) {

    private static final int MAX_NOTICE = 40;
    private static final int MAX_LABEL = 50;

    public ReportDraft {
        requireText(summary, Integer.MAX_VALUE);
        if (improvement != null) {
            requireText(improvement.headline(), Integer.MAX_VALUE);
            requireText(improvement.evidence(), Integer.MAX_VALUE);
            requireText(improvement.suggestedNotice(), MAX_NOTICE);
        }
        insights = List.copyOf(insights);
    }

    /** 문구에 옮긴 리뷰가 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "ReportDraft[insights=" + insights.size() + "]";
    }

    /**
     * 리뷰 하나에서 찾은 메뉴 반응이나 요청.
     *
     * @param label 메뉴 이름이나 요청
     * @param sentiment 요청이면 null
     */
    public record Insight(long replyId, InsightType type, String label, MenuSentiment sentiment) {

        public Insight {
            requireText(label, MAX_LABEL);
            if (type == null) {
                throw new IllegalArgumentException("분석값의 종류가 없습니다.");
            }
            if ((type == InsightType.MENU) != (sentiment != null)) {
                throw new IllegalArgumentException("반응은 메뉴에만 있어야 합니다.");
            }
        }
    }

    /** AI가 쓴 글에는 리뷰가 섞일 수 있어 예외에 넣지 않는다. */
    private static void requireText(String text, int maxLength) {
        if (text == null || text.isBlank() || text.codePointCount(0, text.length()) > maxLength) {
            throw new IllegalArgumentException("문구가 비었거나 너무 깁니다.");
        }
    }
}
