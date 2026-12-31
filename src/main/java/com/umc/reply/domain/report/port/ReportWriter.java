package com.umc.reply.domain.report.port;

/** 리포트의 문구와 분석값을 만드는 AI 함수. 만들지 못하면 예외를 던진다. */
public interface ReportWriter {

    ReportDraft write(ReportMaterial material);
}
