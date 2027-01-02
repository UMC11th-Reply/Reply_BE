package com.umc.reply.domain.admin.feedback.controller;

import com.umc.reply.domain.admin.feedback.dto.AdminFeedbackDetailResponse;
import com.umc.reply.domain.admin.feedback.dto.AdminFeedbackPageResponse;
import com.umc.reply.domain.admin.feedback.dto.FeedbackAnswerRequest;
import com.umc.reply.domain.admin.feedback.enums.FeedbackSort;
import com.umc.reply.domain.admin.feedback.service.AdminFeedbackQueryService;
import com.umc.reply.domain.admin.feedback.service.FeedbackAnswerService;
import com.umc.reply.global.external.storage.StorageClient;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/feedbacks")
public class AdminFeedbackController {

    private final AdminFeedbackQueryService feedbacks;
    private final FeedbackAnswerService answers;
    private final StorageClient storage;

    @GetMapping
    public ApiResponse<AdminFeedbackPageResponse> list(
            @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
            @RequestParam(defaultValue = "LATEST") FeedbackSort sort) {
        return ApiResponse.ok(feedbacks.listForAdmin(page, sort));
    }

    @GetMapping("/{id}")
    public ApiResponse<AdminFeedbackDetailResponse> detail(@PathVariable long id) {
        return ApiResponse.ok(feedbacks.getForAdmin(id));
    }

    @GetMapping("/{id}/images/{position}")
    public ResponseEntity<Void> image(@PathVariable long id, @PathVariable short position) {
        String key = feedbacks.findAdminImageKey(id, position);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(storage.presignAttachment(key, Duration.ofMinutes(5)))
                .build();
    }

    @PostMapping("/{id}/answer")
    public ApiResponse<Void> answer(
            @PathVariable long id, @Valid @RequestBody FeedbackAnswerRequest body) {
        answers.answer(id, body.answer());
        return ApiResponse.ok();
    }
}
