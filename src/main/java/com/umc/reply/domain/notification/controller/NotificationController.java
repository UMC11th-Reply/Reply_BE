package com.umc.reply.domain.notification.controller;

import com.umc.reply.domain.notification.controller.docs.NotificationControllerDocs;
import com.umc.reply.domain.notification.dto.response.NotificationListResponse;
import com.umc.reply.domain.notification.dto.response.NotificationReadAllResponse;
import com.umc.reply.domain.notification.dto.response.NotificationReadResponse;
import com.umc.reply.domain.notification.service.command.NotificationCommandService;
import com.umc.reply.domain.notification.service.query.NotificationQueryService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notifications")
public class NotificationController implements NotificationControllerDocs {

    private final NotificationQueryService notificationQueryService;
    private final NotificationCommandService notificationCommandService;

    @Override
    @GetMapping
    public ApiResponse<NotificationListResponse> getMyNotifications(@LoginMemberId long memberId) {
        return ApiResponse.ok(notificationQueryService.getMyNotifications(memberId));
    }

    @Override
    @PatchMapping("/{notificationId}/read")
    public ApiResponse<NotificationReadResponse> read(
            @LoginMemberId long memberId, @PathVariable long notificationId) {
        return ApiResponse.ok(notificationCommandService.read(memberId, notificationId));
    }

    @Override
    @PatchMapping("/read-all")
    public ApiResponse<NotificationReadAllResponse> readAll(@LoginMemberId long memberId) {
        return ApiResponse.ok(notificationCommandService.readAll(memberId));
    }

    @Override
    @DeleteMapping("/{notificationId}")
    public ApiResponse<Void> delete(
            @LoginMemberId long memberId, @PathVariable long notificationId) {
        notificationCommandService.delete(memberId, notificationId);
        return ApiResponse.ok();
    }
}
