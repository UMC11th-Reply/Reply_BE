package com.umc.reply.domain.store.controller.docs;

import com.umc.reply.domain.store.dto.request.NoticeCreateRequest;
import com.umc.reply.domain.store.dto.request.NoticeOrderRequest;
import com.umc.reply.domain.store.dto.request.NoticeUpdateRequest;
import com.umc.reply.domain.store.dto.response.NoticeListResponse;
import com.umc.reply.domain.store.dto.response.NoticeResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "공지")
public interface NoticeControllerDocs {

    @Operation(
            summary = "[D107] 공지 목록 조회",
            description = "고정, 진행 중·예정, 최근에 끝난 순서입니다. 고정과 진행 중·예정 안에서는 직접 정한 순서를 따릅니다.")
    ApiResponse<NoticeListResponse> getMyNotices(long memberId);

    @Operation(
            summary = "[D107, E101] 공지 추가",
            description =
                    """
                    날짜는 한국 날짜로 오늘이거나 뒤여야 합니다. 고정이면 날짜를 저장하지 않습니다.
                    - 409: NOTICE_LIMIT_EXCEEDED, NOTICE_PIN_LIMIT_EXCEEDED, NOTICE_EVERY_REPLY_EXISTS
                    """)
    ApiResponse<NoticeResponse> create(long memberId, NoticeCreateRequest request);

    @Operation(
            summary = "[D107] 공지 수정·다시 등록",
            description =
                    """
                    바꾼 값만 보냅니다. 고정을 풀거나 끝난 공지를 다시 등록할 때는 날짜 두 개를 모두 보냅니다.
                    - 404: NOTICE_NOT_FOUND
                    - 409: NOTICE_PIN_LIMIT_EXCEEDED, NOTICE_EVERY_REPLY_EXISTS
                    """)
    ApiResponse<NoticeResponse> update(long memberId, long noticeId, NoticeUpdateRequest request);

    @Operation(summary = "[D107] 공지 삭제", description = "- 404: NOTICE_NOT_FOUND")
    ApiResponse<Void> delete(long memberId, long noticeId);

    @Operation(
            summary = "[D107] 공지 순서 바꾸기",
            description = "끝난 공지까지 내 공지 번호를 모두 한 번씩 보냅니다. 빠지거나 겹치면 400입니다.")
    ApiResponse<Void> reorder(long memberId, NoticeOrderRequest request);
}
