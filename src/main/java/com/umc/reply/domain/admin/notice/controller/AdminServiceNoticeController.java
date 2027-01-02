package com.umc.reply.domain.admin.notice.controller;

import com.umc.reply.domain.admin.notice.dto.ServiceNoticeCreateRequest;
import com.umc.reply.domain.admin.notice.dto.ServiceNoticeCreateResponse;
import com.umc.reply.domain.admin.notice.dto.ServiceNoticeResponse;
import com.umc.reply.domain.admin.notice.service.ServiceNoticeQueryService;
import com.umc.reply.domain.notification.service.command.NotificationCommandService;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/service-notices")
public class AdminServiceNoticeController {

    private final NotificationCommandService notifications;
    private final ServiceNoticeQueryService serviceNotices;

    @GetMapping
    public ApiResponse<List<ServiceNoticeResponse>> list() {
        return ApiResponse.ok(serviceNotices.listRecent());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ServiceNoticeCreateResponse> create(
            @Valid @RequestBody ServiceNoticeCreateRequest request) {
        int recipients = notifications.publishServiceNotice(request.title(), request.description());
        return ApiResponse.ok(new ServiceNoticeCreateResponse(recipients));
    }
}
