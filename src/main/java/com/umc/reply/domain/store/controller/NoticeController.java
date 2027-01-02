package com.umc.reply.domain.store.controller;

import com.umc.reply.domain.store.controller.docs.NoticeControllerDocs;
import com.umc.reply.domain.store.dto.request.NoticeCreateRequest;
import com.umc.reply.domain.store.dto.request.NoticeOrderRequest;
import com.umc.reply.domain.store.dto.request.NoticeUpdateRequest;
import com.umc.reply.domain.store.dto.response.NoticeListResponse;
import com.umc.reply.domain.store.dto.response.NoticeResponse;
import com.umc.reply.domain.store.service.command.NoticeCommandService;
import com.umc.reply.domain.store.service.query.NoticeQueryService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/stores/me/notices")
public class NoticeController implements NoticeControllerDocs {

    private final NoticeQueryService noticeQueryService;
    private final NoticeCommandService noticeCommandService;

    @Override
    @GetMapping
    public ApiResponse<NoticeListResponse> getMyNotices(@LoginMemberId long memberId) {
        return ApiResponse.ok(noticeQueryService.getMyNotices(memberId));
    }

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<NoticeResponse> create(
            @LoginMemberId long memberId, @Valid @RequestBody NoticeCreateRequest request) {
        return ApiResponse.ok(noticeCommandService.create(memberId, request));
    }

    @Override
    @PatchMapping("/{noticeId}")
    public ApiResponse<NoticeResponse> update(
            @LoginMemberId long memberId,
            @PathVariable long noticeId,
            @Valid @RequestBody NoticeUpdateRequest request) {
        return ApiResponse.ok(noticeCommandService.update(memberId, noticeId, request));
    }

    @Override
    @DeleteMapping("/{noticeId}")
    public ApiResponse<Void> delete(@LoginMemberId long memberId, @PathVariable long noticeId) {
        noticeCommandService.delete(memberId, noticeId);
        return ApiResponse.ok();
    }

    @Override
    @PutMapping("/order")
    public ApiResponse<Void> reorder(
            @LoginMemberId long memberId, @Valid @RequestBody NoticeOrderRequest request) {
        noticeCommandService.reorder(memberId, request.noticeIds());
        return ApiResponse.ok();
    }
}
