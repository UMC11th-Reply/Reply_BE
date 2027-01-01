package com.umc.reply.domain.report.port;

/** 리포트의 문구와 분석값을 만드는 AI 함수. */
public interface ReportWriter {

    /**
     * 만들지 못하면 예외를 던진다. 시간 초과처럼 다시 부르면 될 수 있는 실패는 횟수를 정해 다시 부른다.
     *
     * @throws NonRetryableReportException 인증이나 입력 오류처럼 다시 불러도 소용없는 실패
     */
    ReportDraft write(ReportMaterial material);
}
