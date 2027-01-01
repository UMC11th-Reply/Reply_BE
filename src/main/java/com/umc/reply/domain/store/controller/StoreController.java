package com.umc.reply.domain.store.controller;

import com.umc.reply.domain.store.controller.docs.StoreControllerDocs;
import com.umc.reply.domain.store.dto.request.StoreUpdateRequest;
import com.umc.reply.domain.store.dto.response.StoreResponse;
import com.umc.reply.domain.store.service.command.StoreCommandService;
import com.umc.reply.domain.store.service.query.StoreQueryService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/stores/me")
public class StoreController implements StoreControllerDocs {

    private final StoreQueryService storeQueryService;
    private final StoreCommandService storeCommandService;

    @Override
    @GetMapping
    public ApiResponse<StoreResponse> getMyStore(@LoginMemberId long memberId) {
        return ApiResponse.ok(storeQueryService.getMyStore(memberId));
    }

    @Override
    @PatchMapping
    public ApiResponse<StoreResponse> updateMyStore(
            @LoginMemberId long memberId, @Valid @RequestBody StoreUpdateRequest request) {
        return ApiResponse.ok(storeCommandService.updateMyStore(memberId, request));
    }
}
