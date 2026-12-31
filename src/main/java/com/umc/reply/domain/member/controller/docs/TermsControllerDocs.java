package com.umc.reply.domain.member.controller.docs;

import com.umc.reply.domain.member.dto.request.TermsAgreementRequest;
import com.umc.reply.domain.member.dto.response.ActiveTermsResponse;
import com.umc.reply.domain.member.dto.response.TermsAgreementResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "약관")
public interface TermsControllerDocs {

    @Operation(summary = "[A105] 지금 쓰는 약관", description = "종류마다 지금 시행 중인 약관을 한 개씩 줍니다.")
    ApiResponse<ActiveTermsResponse> getActive();

    @Operation(
            summary = "[A105] 약관 동의",
            description =
                    """
                    지금 쓰는 약관의 동의 여부를 모두 보냅니다. 필수 약관에 모두 동의해야 저장됩니다.
                    다시 보내면 마지막 값으로 바뀝니다.
                    """)
    ApiResponse<TermsAgreementResponse> agree(long memberId, @Valid TermsAgreementRequest request);
}
