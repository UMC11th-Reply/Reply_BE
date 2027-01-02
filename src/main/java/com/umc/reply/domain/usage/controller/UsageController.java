package com.umc.reply.domain.usage.controller;

import com.umc.reply.domain.usage.controller.docs.UsageControllerDocs;
import com.umc.reply.domain.usage.dto.response.UsageResponse;
import com.umc.reply.domain.usage.service.query.UsageQueryService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/usages/me")
public class UsageController implements UsageControllerDocs {

    private final UsageQueryService usageQueryService;

    @Override
    @GetMapping
    public ApiResponse<UsageResponse> getMyUsage(@LoginMemberId long memberId) {
        return ApiResponse.ok(usageQueryService.getMyUsage(memberId));
    }
}
