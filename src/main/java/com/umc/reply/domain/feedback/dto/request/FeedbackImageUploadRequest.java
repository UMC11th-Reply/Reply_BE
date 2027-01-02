package com.umc.reply.domain.feedback.dto.request;

import com.umc.reply.global.validation.FileSizeDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import tools.jackson.databind.annotation.JsonDeserialize;

public record FeedbackImageUploadRequest(
        @Schema(description = "image/jpeg, image/png, image/heic 중 하나", example = "image/png")
                @NotBlank(message = "사진 형식을 보내 주세요.")
                String contentType,
        @Schema(description = "사진 크기(바이트). 10MB까지", example = "125000")
                @NotNull(message = "사진 크기를 보내 주세요.")
                @Positive(message = "사진 크기는 1바이트 이상이어야 합니다.")
                @JsonDeserialize(using = FileSizeDeserializer.class)
                Long sizeBytes) {}
