package com.umc.reply.domain.generation.controller;

import com.umc.reply.domain.generation.dto.request.GenerationRequests.*;
import com.umc.reply.domain.generation.dto.response.GenerationResponses.*;
import com.umc.reply.domain.generation.service.GenerationService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "답글 생성")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/generations")
public class GenerationController {
    private final GenerationService service;

    @PostMapping
    @Operation(summary = "답글 자동 생성", description = "고객 리뷰를 붙여넣고 말투 칩을 선택하면 호출합니다. 별점은 선택 사항입니다.")
    public ApiResponse<Generated> create(
            @LoginMemberId long memberId,
            @RequestHeader("Idempotency-Key") UUID key,
            @Valid @RequestBody Create body) {
        return ApiResponse.ok(service.create(memberId, key, body));
    }

    @PostMapping("/{generationId}/regenerate")
    @Operation(
            summary = "같은 고객 리뷰로 답글 다시 만들기",
            description =
                    "↻ 후 말투를 고르거나 상황을 변경했을 때 호출합니다. 수동 분류는 situation과 causes를 함께 전송합니다. 추가 차감은 없습니다.")
    public ApiResponse<Generated> regenerate(
            @LoginMemberId long memberId,
            @Positive @PathVariable long generationId,
            @Valid @RequestBody Regenerate body) {
        return ApiResponse.ok(service.regenerate(memberId, generationId, body));
    }

    @PostMapping("/polish")
    @Operation(
            summary = "AI 자동 변환 · 사장님 답글 다듬기",
            description =
                    "사장님 초안을 정중한 답글 한 개로 바꿉니다. 키보드는 결과를 누를 때만 원문을 교체합니다. ↻는 원래 초안과 직전 generationId를 전송합니다.")
    public ApiResponse<Polished> polish(
            @LoginMemberId long memberId,
            @RequestHeader("Idempotency-Key") UUID key,
            @Valid @RequestBody Polish body) {
        return ApiResponse.ok(service.polish(memberId, key, body));
    }
}
