package com.umc.reply.domain.member.dto.response;

import com.umc.reply.domain.auth.enums.SocialProvider;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public record MyInfoResponse(
        @Schema(description = "회원 번호", example = "1") long id,
        @Schema(description = "가입한 방식", example = "KAKAO") SocialProvider provider,
        @Schema(description = "필수 약관에 모두 동의했는지", example = "true") boolean requiredTermsAgreed,
        @Schema(description = "프로필 사진 주소. 1시간 동안 볼 수 있고, 사진이 없으면 null", nullable = true)
                String profileImageUrl,
        @Schema(description = "가입 시각", example = "2026-12-28T14:00:00+09:00")
                OffsetDateTime createdAt) {}
