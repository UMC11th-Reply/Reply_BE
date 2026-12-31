package com.umc.reply.domain.reply.controller.docs;

import com.umc.reply.domain.reply.dto.request.ReplySaveRequest;
import com.umc.reply.domain.reply.dto.response.ReplySaveResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;

@Tag(name = "답글 기록")
public interface ReplyControllerDocs {

    @Operation(
            summary = "[C104, C110] 고른 답글 저장",
            description =
                    """
                    AI 답글이나 AI 다듬기 결과를 답글창에 넣을 때 부릅니다. 기본 문구를 넣을 때는 부르지 않습니다.
                    같은 키와 같은 내용으로 다시 보내면 처음 저장한 결과를 돌려줍니다. 리뷰의 개인정보는 저장하기 전에 한 번 더 지웁니다.
                    리뷰 없이 다듬었으면 review, rating, situation은 null, causes는 [], urgent는 false로 보냅니다.
                    - 404: GENERATION_NOT_FOUND (내 기록이 아니거나, 생성 중이거나 실패한 기록)
                    - 409: COMMON_DUPLICATE_REQUEST (같은 키로 다른 내용을 보냄)
                    """)
    ApiResponse<ReplySaveResponse> save(
            long memberId,
            @Parameter(
                            description = "답글을 넣을 때마다 새로 만드는 UUID. 재시도할 때는 같은 값",
                            example = "6f1c2a9e-3b57-4d1f-9a40-2f6f0c1b7e55")
                    UUID requestKey,
            ReplySaveRequest request);
}
