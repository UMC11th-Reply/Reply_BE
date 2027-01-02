package com.umc.reply.domain.generation.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record AddToneSampleRequest(
        @NotBlank @Schema(maxLength = 100, example = "맛있게 드셔 주셔서 감사해요!") String content) {}
