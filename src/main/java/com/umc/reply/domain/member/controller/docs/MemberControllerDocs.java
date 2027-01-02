package com.umc.reply.domain.member.controller.docs;

import com.umc.reply.domain.member.dto.request.NotificationSettingsRequest;
import com.umc.reply.domain.member.dto.response.MyInfoResponse;
import com.umc.reply.domain.member.dto.response.NotificationSettingsResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "회원")
public interface MemberControllerDocs {

    @Operation(summary = "[G103] 내 계정", description = "로그인한 회원의 정보를 줍니다.")
    ApiResponse<MyInfoResponse> getMyInfo(long memberId);

    @Operation(summary = "[G103] 알림 설정 보기", description = "회원의 알림 설정을 줍니다.")
    ApiResponse<NotificationSettingsResponse> getSettings(long memberId);

    @Operation(
            summary = "[G103] 알림 설정 바꾸기",
            description =
                    """
                    바꿀 값만 보냅니다. null은 보낼 수 없습니다.
                    전체 알림을 끄면 푸시만 보내지 않고, 나머지 설정과 앱의 알림 목록은 그대로입니다.
                    """)
    ApiResponse<NotificationSettingsResponse> changeSettings(
            long memberId, NotificationSettingsRequest request);
}
