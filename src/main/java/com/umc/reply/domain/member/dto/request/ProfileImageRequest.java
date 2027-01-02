package com.umc.reply.domain.member.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record ProfileImageRequest(
        @Schema(description = "업로드 주소와 함께 받은 사진 키", example = "profile/1/9d2f.png")
                @NotBlank(message = "사진 키를 보내 주세요.")
                String imageKey) {}
