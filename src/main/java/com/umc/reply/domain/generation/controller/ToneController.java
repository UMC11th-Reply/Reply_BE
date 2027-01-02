package com.umc.reply.domain.generation.controller;

import com.umc.reply.domain.generation.dto.request.ToneSampleRequest;
import com.umc.reply.domain.generation.dto.request.UpdateToneRequest;
import com.umc.reply.domain.generation.dto.response.ToneResponse;
import com.umc.reply.domain.generation.dto.response.ToneSampleResponse;
import com.umc.reply.domain.generation.service.ToneService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@Tag(name = "말투 관리")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/tones/me")
public class ToneController {
    private final ToneService service;

    @Operation(summary = "말투 설정과 직접 추가한 예시 조회")
    @GetMapping
    public ApiResponse<ToneResponse> get(Principal principal) {
        return ApiResponse.ok(service.get(memberId(principal)));
    }

    @Operation(summary = "기본 말투 또는 채택 답글 반영 여부 변경")
    @PatchMapping
    public ApiResponse<ToneResponse> update(
            Principal principal, @RequestBody UpdateToneRequest request) {
        return ApiResponse.ok(service.update(memberId(principal), request));
    }

    @Operation(summary = "내 말투 예시 추가", description = "직접 등록은 최대 20개이며, 중복 또는 한도 초과 시 409를 반환합니다.")
    @PostMapping("/samples")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ToneSampleResponse> add(
            Principal principal, @Valid @RequestBody ToneSampleRequest request) {
        return ApiResponse.ok(service.addSample(memberId(principal), request.content()));
    }

    @Operation(
            summary = "직접 추가한 내 말투 예시 수정",
            description = "등록 순서를 유지합니다. 대상이 없으면 404, 다른 예시와 중복되면 409를 반환합니다.")
    @PatchMapping("/samples/{sampleId}")
    public ApiResponse<ToneSampleResponse> updateSample(
            Principal principal,
            @Positive @PathVariable long sampleId,
            @Valid @RequestBody ToneSampleRequest request) {
        return ApiResponse.ok(
                service.updateSample(memberId(principal), sampleId, request.content()));
    }

    @Operation(summary = "직접 추가한 내 말투 예시 삭제")
    @DeleteMapping("/samples/{sampleId}")
    public ApiResponse<Void> delete(Principal principal, @Positive @PathVariable long sampleId) {
        service.deleteSample(memberId(principal), sampleId);
        return ApiResponse.ok();
    }

    // 인증된 주체의 이름은 accessToken의 회원 번호(sub)다.
    private static long memberId(Principal principal) {
        if (principal != null) {
            try {
                long id = Long.parseLong(principal.getName());
                if (id > 0) return id;
            } catch (NumberFormatException ignored) {
                // 회원 번호가 아닌 인증 주체는 허용하지 않는다.
            }
        }
        throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
}
