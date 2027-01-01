package com.umc.reply.domain.report.dto.response;

import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.domain.reply.enums.ReviewSituation;
import com.umc.reply.domain.report.entity.ReportImprovement;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.List;

public record ReportResponse(
        @Schema(description = "대상 월", example = "2026-11") String yearMonth,
        @Schema(
                        description = "요약. 다시 만드는 중이면 null",
                        example = "라떼 칭찬이 많았고 포장 관련 의견이 늘었어요.",
                        nullable = true)
                String summary,
        @Schema(description = "이달의 리뷰 건수") Counts counts,
        @Schema(description = "지난달 리뷰 건수. 지난달 자료가 없으면 null", nullable = true) Counts previousCounts,
        @Schema(description = "상황 5개의 건수. 0건도 포함") List<SituationCount> situations,
        @Schema(description = "불만 리뷰에 많은 원인. 3개까지, 많은 순") List<Issue> topIssues,
        @Schema(description = "고쳐볼 점. 다시 만드는 중이면 null", nullable = true)
                ReportImprovement improvement,
        @Schema(description = "메뉴 반응. 3개까지, 좋은 반응이 많은 순") List<MenuReaction> menuReactions,
        @Schema(description = "칭찬 리뷰. 2개까지, 최신순") List<PraiseQuote> praiseQuotes,
        @Schema(description = "손님의 요청. 3개까지, 많은 순") List<RequestCount> requests) {

    /** 리뷰가 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "ReportResponse[yearMonth=" + yearMonth + "]";
    }

    @Schema(name = "ReportCounts")
    public record Counts(
            @Schema(description = "전체. 같은 리뷰로 저장한 답글은 1건으로 셈", example = "38") long total,
            @Schema(description = "칭찬", example = "24") long praise,
            @Schema(description = "확인 필요. 전체에서 칭찬을 뺀 건수", example = "14") long needsCheck) {}

    @Schema(name = "ReportSituationCount")
    public record SituationCount(
            @Schema(description = "상황", example = "PRAISE") ReviewSituation situation,
            @Schema(description = "건수", example = "24") long count) {}

    @Schema(name = "ReportIssue")
    public record Issue(
            @Schema(description = "원인", example = "PACKAGING") ReviewCause cause,
            @Schema(description = "이달의 건수", example = "5") long count,
            @Schema(description = "지난달 건수. 지난달 자료가 없으면 null", example = "3", nullable = true)
                    Long previousCount) {}

    @Schema(name = "ReportMenuReaction")
    public record MenuReaction(
            @Schema(description = "메뉴 이름", example = "라떼") String menu,
            @Schema(description = "좋은 반응", example = "9") long good,
            @Schema(description = "나쁜 반응", example = "1") long bad) {}

    @Schema(name = "ReportPraiseQuote")
    public record PraiseQuote(
            @Schema(description = "답글 상세를 볼 때 쓰는 번호", example = "14") long replyId,
            @Schema(description = "개인정보를 지운 리뷰", example = "라떼 향이 좋아요.") String review,
            @Schema(description = "별점 1~5. 고르지 않았으면 null", example = "5", nullable = true)
                    Short rating,
            @Schema(description = "답글을 저장한 시각", example = "2026-11-26T12:00:00+09:00")
                    OffsetDateTime createdAt) {}

    @Schema(name = "ReportRequestCount")
    public record RequestCount(
            @Schema(description = "요청", example = "얼음 적게") String label,
            @Schema(description = "건수", example = "3") long count) {}
}
