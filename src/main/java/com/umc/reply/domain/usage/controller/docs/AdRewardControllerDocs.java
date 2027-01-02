package com.umc.reply.domain.usage.controller.docs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

@Tag(name = "광고")
public interface AdRewardControllerDocs {

    @Operation(
            summary = "[C108] 광고 보상 콜백",
            description =
                    """
                    AdMob 서버가 부릅니다. 앱은 부르지 않습니다. 성공하면 본문이 없습니다.
                    - 앱은 광고를 띄울 때 user_id에 회원 번호를 넣습니다.
                    - 같은 transaction_id는 5회를 한 번만 더하고 200으로 답합니다.
                    - 400: AD_SIGNATURE_INVALID
                    """)
    @SecurityRequirements
    void receive(HttpServletRequest request);
}
