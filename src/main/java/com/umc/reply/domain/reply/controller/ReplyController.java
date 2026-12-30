package com.umc.reply.domain.reply.controller;

import com.umc.reply.domain.reply.controller.docs.ReplyControllerDocs;
import com.umc.reply.domain.reply.dto.request.ReplySaveRequest;
import com.umc.reply.domain.reply.dto.response.ReplySaveResponse;
import com.umc.reply.domain.reply.service.command.ReplyCommandService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/replies")
public class ReplyController implements ReplyControllerDocs {

    private final ReplyCommandService replyCommandService;

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReplySaveResponse> save(
            @LoginMemberId long memberId,
            @RequestHeader("Idempotency-Key") UUID requestKey,
            @Valid @RequestBody ReplySaveRequest request) {
        return ApiResponse.ok(replyCommandService.save(memberId, requestKey, request));
    }
}
