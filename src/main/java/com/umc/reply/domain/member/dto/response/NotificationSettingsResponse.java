package com.umc.reply.domain.member.dto.response;

import com.umc.reply.domain.member.entity.Member;
import io.swagger.v3.oas.annotations.media.Schema;

public record NotificationSettingsResponse(
        @Schema(description = "전체 알림. 꺼져 있으면 푸시만 보내지 않음", example = "true") boolean allAlert,
        @Schema(description = "크레딧 알림", example = "true") boolean creditAlert,
        @Schema(description = "서비스 공지 알림", example = "false") boolean serviceAlert,
        @Schema(description = "월간 리포트 알림", example = "true") boolean reportAlert) {

    public static NotificationSettingsResponse from(Member member) {
        return new NotificationSettingsResponse(
                member.isAllAlert(),
                member.isCreditAlert(),
                member.isServiceAlert(),
                member.isReportAlert());
    }
}
