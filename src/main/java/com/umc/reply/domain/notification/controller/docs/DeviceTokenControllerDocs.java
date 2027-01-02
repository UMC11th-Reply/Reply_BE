package com.umc.reply.domain.notification.controller.docs;

import com.umc.reply.domain.notification.dto.request.DeviceTokenRegisterRequest;
import com.umc.reply.domain.notification.dto.response.DeviceTokenResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "알림")
public interface DeviceTokenControllerDocs {

    @Operation(
            summary = "[D108] 푸시 기기 토큰 등록",
            description =
                    """
                    로그인한 뒤 휴대폰 알림을 허용했을 때와 기기 토큰이 바뀌었을 때 부릅니다.
                    같은 토큰을 다시 보내면 등록 시각만 바뀌고, 다른 회원의 토큰이었으면 이 회원의 것으로 바뀝니다.
                    지우는 API는 없습니다. 로그아웃할 때 함께 지웁니다.
                    """)
    ApiResponse<DeviceTokenResponse> register(
            long memberId, @Valid DeviceTokenRegisterRequest request);
}
