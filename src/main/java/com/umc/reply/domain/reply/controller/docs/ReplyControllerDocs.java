package com.umc.reply.domain.reply.controller.docs;

import com.umc.reply.domain.reply.dto.request.ReplySaveRequest;
import com.umc.reply.domain.reply.dto.request.ReplySearchRequest;
import com.umc.reply.domain.reply.dto.response.ReplyListResponse;
import com.umc.reply.domain.reply.dto.response.ReplyResponse;
import com.umc.reply.domain.reply.dto.response.ReplySaveResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;

@Tag(name = "답글 기록")
public interface ReplyControllerDocs {

    @Operation(
            summary = "[C104, C110] 고른 답글 저장",
            description =
                    """
                    AI 답글이나 AI 다듬기 결과를 답글창에 넣을 때 부릅니다. 기본 문구를 넣을 때는 부르지 않습니다.
                    같은 키와 같은 내용으로 다시 보내면 처음 저장한 결과를 돌려줍니다. 리뷰의 개인정보는 저장하기 전에 한 번 더 지웁니다.
                    리뷰 없이 다듬었으면 review, rating, situation은 null, causes는 [], urgent는 false로 보냅니다.
                    - 404: GENERATION_NOT_FOUND
                    - 409: COMMON_DUPLICATE_REQUEST (같은 키로 다른 내용을 보냄)
                    """)
    ApiResponse<ReplySaveResponse> save(
            long memberId,
            @Parameter(
                            description = "답글을 넣을 때마다 새로 만드는 UUID. 재시도할 때는 같은 값",
                            example = "6f1c2a9e-3b57-4d1f-9a40-2f6f0c1b7e55")
                    UUID requestKey,
            @Valid ReplySaveRequest request);

    @Operation(
            summary = "[F101, F101-0, E101] 답글 목록과 검색",
            description =
                    """
                    최신순입니다. 보낸 조건을 모두 만족하는 답글만 돌려주고, 조건이 없으면 모든 답글을 돌려줍니다.
                    첫 페이지는 cursor 없이 부르고, 다음부터 받은 nextCursor를 같은 조건과 함께 보냅니다.
                    causeCounts는 필터, 원인과 관계없이 검색어와 월 또는 기간에 맞는 불만 답글로 셉니다.
                    - 400: COMMON_INVALID_INPUT (월과 기간을 함께 보냄, 시작일이나 종료일 하나만 보냄)
                    """)
    ApiResponse<ReplyListResponse> getMyReplies(
            long memberId, @ParameterObject @Valid ReplySearchRequest request);

    @Operation(summary = "[F102] 답글 상세", description = "- 404: REPLY_NOT_FOUND (지웠거나 내 가게의 답글이 아님)")
    ApiResponse<ReplyResponse> getMyReply(long memberId, @Positive long replyId);
}
