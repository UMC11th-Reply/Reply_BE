package com.umc.reply.domain.member.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record TermsAgreementRequest(
        @Schema(description = "지금 쓰는 약관을 모두 보냄") @NotEmpty(message = "약관 동의 여부를 보내 주세요.")
                List<@NotNull(message = "약관 동의 여부를 보내 주세요.") @Valid Agreement> agreements) {

    public record Agreement(
            @Schema(description = "지금 쓰는 약관의 번호", example = "1")
                    @NotNull(message = "약관 번호를 보내 주세요.")
                    Long termsId,
            @Schema(description = "동의 여부. 필수 약관은 true여야 함", example = "true")
                    @NotNull(message = "동의 여부를 보내 주세요.")
                    Boolean agreed) {}
}
