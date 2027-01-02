package com.umc.reply.domain.feedback.controller.docs;

import com.umc.reply.domain.feedback.dto.request.FeedbackCreateRequest;
import com.umc.reply.domain.feedback.dto.request.FeedbackImageUploadRequest;
import com.umc.reply.domain.feedback.dto.response.FeedbackCreateResponse;
import com.umc.reply.domain.feedback.dto.response.FeedbackDetailResponse;
import com.umc.reply.domain.feedback.dto.response.FeedbackImageUploadResponse;
import com.umc.reply.domain.feedback.dto.response.FeedbackListResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

@Tag(name = "문의")
public interface FeedbackControllerDocs {

    @Operation(
            summary = "[G104] 사진 업로드 URL 발급",
            description =
                    """
                    사진 한 장마다 한 번 부릅니다. 받은 uploadUrl에 10분 안에 PUT으로 사진을 올립니다.
                    - Content-Type은 이 요청에 보낸 contentType과 같아야 하고, 크기도 sizeBytes와 같아야 합니다.
                    - uploadUrl에는 Authorization 헤더를 보내지 않습니다.
                    - 400: FEEDBACK_IMAGE_INVALID (JPG, PNG, HEIC가 아니거나 10MB 초과)
                    """)
    ApiResponse<FeedbackImageUploadResponse> issueImageUploadUrl(
            long memberId, @Valid FeedbackImageUploadRequest request);

    @Operation(
            summary = "[G104] 문의 등록",
            description =
                    """
                    같은 문의를 다시 보낼 때는 Idempotency-Key도 그대로 보냅니다. 처음 접수한 결과를 돌려줍니다.
                    - AWKWARD가 아니면 title과 content가, BUG는 reproduction이, AWKWARD는 reason이 필수입니다.
                    - 400: FEEDBACK_IMAGE_INVALID (다른 회원의 키, 업로드 전, 중복, 3장 초과, BUG가 아닌 첨부)
                    - 409: COMMON_DUPLICATE_REQUEST (같은 키로 다른 내용을 보냄)
                    """)
    ApiResponse<FeedbackCreateResponse> create(
            long memberId, UUID idempotencyKey, @Valid FeedbackCreateRequest request);

    @Operation(
            summary = "[G104] 내 문의 목록",
            description =
                    """
                    최신순입니다. 첫 페이지는 cursor 없이 부르고, 다음부터 받은 nextCursor를 그대로 보냅니다.
                    size는 100을 넘게 보내도 100건까지만 돌려줍니다.
                    """)
    ApiResponse<FeedbackListResponse> getMyFeedbacks(
            long memberId, @Positive int size, String cursor);

    @Operation(
            summary = "[G104] 내 문의 상세",
            description = "사진 주소는 부를 때마다 새로 만들고 10분 뒤 만료됩니다.\n- 404: FEEDBACK_NOT_FOUND")
    ApiResponse<FeedbackDetailResponse> getMyFeedback(long memberId, @Positive long feedbackId);
}
