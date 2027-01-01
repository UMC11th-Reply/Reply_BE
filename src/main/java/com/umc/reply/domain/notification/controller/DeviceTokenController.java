package com.umc.reply.domain.notification.controller;

import com.umc.reply.domain.notification.controller.docs.DeviceTokenControllerDocs;
import com.umc.reply.domain.notification.dto.request.DeviceTokenRegisterRequest;
import com.umc.reply.domain.notification.dto.response.DeviceTokenResponse;
import com.umc.reply.domain.notification.service.command.DeviceTokenCommandService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/members/me/device-tokens")
public class DeviceTokenController implements DeviceTokenControllerDocs {

    private final DeviceTokenCommandService deviceTokenCommandService;

    @Override
    @PutMapping
    public ApiResponse<DeviceTokenResponse> register(
            @LoginMemberId long memberId, @RequestBody DeviceTokenRegisterRequest request) {
        return ApiResponse.ok(deviceTokenCommandService.register(memberId, request.token()));
    }
}
