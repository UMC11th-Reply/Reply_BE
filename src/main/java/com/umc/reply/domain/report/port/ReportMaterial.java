package com.umc.reply.domain.report.port;

import com.umc.reply.domain.reply.dto.response.MonthlyReviewResponse;
import com.umc.reply.domain.report.dto.response.ReportResponse.Counts;
import com.umc.reply.domain.report.dto.response.ReportResponse.Issue;
import com.umc.reply.domain.report.dto.response.ReportResponse.SituationCount;
import java.time.YearMonth;
import java.util.List;

/**
 * AI가 리포트를 쓸 때 보는 자료. 건수는 앱의 리포트에 나오는 값과 같다.
 *
 * @param reviews 이달의 리뷰. 같은 리뷰는 한 번만 있다
 * @param previousCounts 지난달 건수. 지난달 자료가 없으면 null
 * @param replyIds 이달과 지난달 건수에 쓴 답글. 하나라도 지워지면 이 자료로 만든 문구를 쓸 수 없다
 */
public record ReportMaterial(
        YearMonth yearMonth,
        List<MonthlyReviewResponse> reviews,
        Counts counts,
        Counts previousCounts,
        List<SituationCount> situations,
        List<Issue> topIssues,
        List<Long> replyIds) {

    /** 리뷰가 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "ReportMaterial[yearMonth=" + yearMonth + "]";
    }
}
