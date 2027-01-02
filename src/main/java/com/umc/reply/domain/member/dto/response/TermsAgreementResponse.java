package com.umc.reply.domain.member.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record TermsAgreementResponse(
        @Schema(description = "필수 약관에 모두 동의했는지. 시행 중인 필수 약관이 없으면 false", example = "true")
                boolean requiredTermsAgreed) {}
