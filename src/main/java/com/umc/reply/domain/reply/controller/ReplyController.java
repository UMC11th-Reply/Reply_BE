package com.umc.reply.domain.reply.controller;

import com.umc.reply.domain.reply.controller.docs.ReplyControllerDocs;
import com.umc.reply.domain.reply.dto.request.ReplySaveRequest;
import com.umc.reply.domain.reply.dto.request.ReplySearchRequest;
import com.umc.reply.domain.reply.dto.response.ReplyDeleteAllResponse;
import com.umc.reply.domain.reply.dto.response.ReplyListResponse;
import com.umc.reply.domain.reply.dto.response.ReplyResponse;
import com.umc.reply.domain.reply.dto.response.ReplySaveResponse;
import com.umc.reply.domain.reply.service.command.ReplyCommandService;
import com.umc.reply.domain.reply.service.command.ReplyDeleteCommandService;
import com.umc.reply.domain.reply.service.query.ReplyQueryService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/replies")
public class ReplyController implements ReplyControllerDocs {

    private final ReplyQueryService replyQueryService;
    private final ReplyCommandService replyCommandService;
    private final ReplyDeleteCommandService replyDeleteCommandService;

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReplySaveResponse> save(
            @LoginMemberId long memberId,
            @RequestHeader("Idempotency-Key") UUID requestKey,
            @RequestBody ReplySaveRequest request) {
        return ApiResponse.ok(replyCommandService.save(memberId, requestKey, request));
    }

    @Override
    @GetMapping
    public ApiResponse<ReplyListResponse> getMyReplies(
            @LoginMemberId long memberId, @ModelAttribute ReplySearchRequest request) {
        return ApiResponse.ok(replyQueryService.getMyReplies(memberId, request));
    }

    @Override
    @GetMapping("/{replyId}")
    public ApiResponse<ReplyResponse> getMyReply(
            @LoginMemberId long memberId, @PathVariable long replyId) {
        return ApiResponse.ok(replyQueryService.getMyReply(memberId, replyId));
    }

    @Override
    @DeleteMapping("/{replyId}")
    public ApiResponse<Void> delete(@LoginMemberId long memberId, @PathVariable long replyId) {
        replyDeleteCommandService.delete(memberId, replyId);
        return ApiResponse.ok();
    }

    @Override
    @DeleteMapping
    public ApiResponse<ReplyDeleteAllResponse> deleteAll(
            @LoginMemberId long memberId,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        return ApiResponse.ok(replyDeleteCommandService.deleteAll(memberId, startDate, endDate));
    }
}
