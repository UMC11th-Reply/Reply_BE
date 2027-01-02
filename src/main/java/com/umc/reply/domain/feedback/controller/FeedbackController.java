package com.umc.reply.domain.feedback.controller;

import com.umc.reply.domain.feedback.controller.docs.FeedbackControllerDocs;
import com.umc.reply.domain.feedback.dto.request.FeedbackCreateRequest;
import com.umc.reply.domain.feedback.dto.request.FeedbackImageUploadRequest;
import com.umc.reply.domain.feedback.dto.response.FeedbackCreateResponse;
import com.umc.reply.domain.feedback.dto.response.FeedbackDetailResponse;
import com.umc.reply.domain.feedback.dto.response.FeedbackImageUploadResponse;
import com.umc.reply.domain.feedback.dto.response.FeedbackListResponse;
import com.umc.reply.domain.feedback.service.command.FeedbackCommandService;
import com.umc.reply.domain.feedback.service.command.FeedbackImageCommandService;
import com.umc.reply.domain.feedback.service.query.FeedbackQueryService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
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
@RequestMapping("/api/v1/feedbacks")
public class FeedbackController implements FeedbackControllerDocs {

    private final FeedbackQueryService feedbackQueryService;
    private final FeedbackCommandService feedbackCommandService;
    private final FeedbackImageCommandService feedbackImageCommandService;

    @Override
    @PostMapping("/images/presigned-url")
    public ApiResponse<FeedbackImageUploadResponse> issueImageUploadUrl(
            @LoginMemberId long memberId, @RequestBody FeedbackImageUploadRequest request) {
        return ApiResponse.ok(feedbackImageCommandService.issueUploadUrl(memberId, request));
    }

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<FeedbackCreateResponse> create(
            @LoginMemberId long memberId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @RequestBody FeedbackCreateRequest request) {
        return ApiResponse.ok(feedbackCommandService.create(memberId, idempotencyKey, request));
    }

    @Override
    @GetMapping
    public ApiResponse<FeedbackListResponse> getMyFeedbacks(
            @LoginMemberId long memberId,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String cursor) {
        return ApiResponse.ok(feedbackQueryService.getMyFeedbacks(memberId, size, cursor));
    }

    @Override
    @GetMapping("/{feedbackId}")
    public ApiResponse<FeedbackDetailResponse> getMyFeedback(
            @LoginMemberId long memberId, @PathVariable long feedbackId) {
        return ApiResponse.ok(feedbackQueryService.getMyFeedback(memberId, feedbackId));
    }
}
