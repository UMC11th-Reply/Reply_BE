package com.umc.reply.domain.report.port;

/** 인증이나 입력 오류처럼 다시 불러도 소용없는 실패. 원인을 고칠 때까지 AI를 부르지 않는다. */
public class NonRetryableReportException extends RuntimeException {

    public NonRetryableReportException(Throwable cause) {
        super(cause);
    }
}
